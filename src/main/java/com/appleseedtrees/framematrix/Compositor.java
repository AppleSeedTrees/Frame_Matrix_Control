package com.appleseedtrees.framematrix;

import java.time.Clock;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Decides what each side shows. Every {@link #TICK_MS} it builds the image for
 * each side from that side's chosen {@link Source} and hands both to the
 * {@link DisplayManager}. When nothing is lit, the modules go to sleep.
 */
public final class Compositor implements FrameSink, AutoCloseable
{
	private static final Logger log = Logger.getLogger(Compositor.class.getName());

	/** 10 frames a second: smooth enough for the flames, within what the USB link keeps up with. */
	static final long TICK_MS = 100;
	/** An app that has sent nothing for this long counts as gone. The RuneLite plugin resends every 10 s. */
	static final long APP_TIMEOUT_MS = 30_000;
	static final long IDENTIFY_MS = 4_000;

	/** What the modules are showing now, for the window's preview. */
	public static final class Snapshot
	{
		public final byte[] left;
		public final byte[] right;
		public final int peak;
		/** The Contrast slider when this was drawn, 0..100. */
		public final int contrast;
		public final boolean appSending;

		Snapshot(byte[] left, byte[] right, int peak, int contrast, boolean appSending)
		{
			this.left = left;
			this.right = right;
			this.peak = peak;
			this.contrast = contrast;
			this.appSending = appSending;
		}

		/** The shading the modules use for this picture, so the preview can match them. */
		public Shading shading()
		{
			return Shading.forContrast(peak, contrast);
		}

		public byte[] image(Side side)
		{
			return side == Side.LEFT ? left : right;
		}
	}

	private final DisplayManager displays;
	private final Settings settings;
	private final SystemStats stats;
	private final Clock clock;
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "compositor");
		t.setDaemon(true);
		return t;
	});

	private volatile Frame appFrame;
	private volatile long appFrameAt;
	private volatile long identifyUntil;
	private volatile Snapshot snapshot = new Snapshot(new byte[Frame.PIXELS], new byte[Frame.PIXELS],
		Shading.DEFAULT_PEAK, 0, false);
	private boolean dark = true;
	private final CountdownTimer countdown;
	/** Battery charge while on battery, or -1 when plugged in; set by the app, -1 in tests. */
	private volatile java.util.function.IntSupplier battery = () -> -1;
	/** Eased bar fills, so bars glide instead of jumping every half second. */
	private final Map<Metric, Double> eased = new EnumMap<>(Metric.class);
	/** One sample a second of every reading, for the waterfall style. */
	static final long HISTORY_MS = 1_000;
	private final Map<Metric, History> histories = new EnumMap<>(Metric.class);
	private long nextSample = Long.MIN_VALUE;
	/** Per-thread CPU loads; set by the app, empty in tests unless a test sets it. */
	private volatile java.util.function.Supplier<double[]> cores = () -> new double[0];
	/** Twice a second, the per-thread loads for the heatmap, newest first. */
	static final long CORE_SAMPLE_MS = 500;
	private final java.util.ArrayDeque<double[]> coreHistory = new java.util.ArrayDeque<>();
	private long nextCoreSample = Long.MIN_VALUE;

	public Compositor(DisplayManager displays, Settings settings, SystemStats stats, Clock clock)
	{
		this.displays = displays;
		this.settings = settings;
		this.stats = stats;
		this.clock = clock;
		this.countdown = new CountdownTimer(clock);
	}

	/** Where the battery saver reads the charge: a percent while on battery, else -1. */
	public void setBattery(java.util.function.IntSupplier battery)
	{
		this.battery = battery;
	}

	/** Where the heatmap reads each CPU thread's load, 0..1. */
	public void setCores(java.util.function.Supplier<double[]> cores)
	{
		this.cores = cores;
	}

	/** What the battery saver is doing now: OFF when it isn't acting. */
	BatterySaver batterySaving()
	{
		BatterySaver saver = settings.batterySaver();
		if (saver == BatterySaver.OFF)
		{
			return BatterySaver.OFF;
		}
		int charge = battery.getAsInt();
		return charge >= 0 && charge <= settings.batteryLevel() ? saver : BatterySaver.OFF;
	}

	/** The countdown timer, which takes over both modules while it runs. */
	public CountdownTimer countdown()
	{
		return countdown;
	}

	public void start()
	{
		timer.scheduleWithFixedDelay(() ->
		{
			try
			{
				tick();
			}
			catch (RuntimeException e)
			{
				log.log(Level.WARNING, "Compositor tick failed", e);
			}
		}, 0, TICK_MS, TimeUnit.MILLISECONDS);
	}

	@Override
	public void submit(Frame frame)
	{
		appFrame = frame;
		appFrameAt = clock.millis();
	}

	@Override
	public void clear()
	{
		appFrame = null;
	}

	/** Show L and R on the modules for a few seconds, so the user can check the sides. */
	public void identify()
	{
		identifyUntil = clock.millis() + IDENTIFY_MS;
	}

	public Snapshot snapshot()
	{
		return snapshot;
	}

	public boolean appSending()
	{
		Frame f = appFrame;
		return f != null && clock.millis() - appFrameAt < APP_TIMEOUT_MS;
	}

	/** Build both images and send them. Package-private for tests. */
	synchronized void tick()
	{
		long now = clock.millis();
		boolean app = appSending();
		for (Metric m : Metric.values())
		{
			double target = stats.read(m).fraction;
			double now0 = eased.getOrDefault(m, target);
			eased.put(m, now0 + (target - now0) * 0.25);
		}
		if (now >= nextSample)
		{
			sampleHistory();
			nextSample = nextSample == Long.MIN_VALUE || now - nextSample > HISTORY_MS
				? now + HISTORY_MS : nextSample + HISTORY_MS;
		}
		if (now >= nextCoreSample)
		{
			sampleCores();
			nextCoreSample = nextCoreSample == Long.MIN_VALUE || now - nextCoreSample > CORE_SAMPLE_MS
				? now + CORE_SAMPLE_MS : nextCoreSample + CORE_SAMPLE_MS;
		}
		byte[] left;
		byte[] right;
		if (now < identifyUntil)
		{
			left = Glyphs.bigLetter('L');
			right = Glyphs.bigLetter('R');
		}
		else
		{
			BatterySaver saving = batterySaving();
			// Turned off on low battery; a timer the user started still shows.
			left = saving == BatterySaver.BLANK ? null : imageFor(Side.LEFT, app);
			right = saving == BatterySaver.BLANK ? null : imageFor(Side.RIGHT, app);
			CountdownTimer.State timerState = countdown.state();
			if (timerState != CountdownTimer.State.IDLE)
			{
				boolean fading = timerState == CountdownTimer.State.FADING;
				CountdownTimer.State shown = fading ? countdown.fadingFrom() : timerState;
				byte[] timerLeft = timerImage(shown, Side.LEFT);
				byte[] timerRight = timerImage(shown, Side.RIGHT);
				if (fading)
				{
					// Fade from the timer back to whatever the sides normally show.
					double k = countdown.fadeProgress();
					left = TimerFace.blend(timerLeft, left, k);
					right = TimerFace.blend(timerRight, right, k);
				}
				else
				{
					left = timerLeft;
					right = timerRight;
				}
			}
		}
		int peak = Settings.peakFor(settings.brightness());
		if (batterySaving() == BatterySaver.DIM)
		{
			peak = Math.max(Shading.DEFAULT_FLOOR, peak / 2);
		}
		int contrast = settings.contrast();
		displays.setContrast(contrast);
		snapshot = new Snapshot(left == null ? new byte[Frame.PIXELS] : left,
			right == null ? new byte[Frame.PIXELS] : right, peak, contrast, app);

		if (left == null && right == null)
		{
			if (!dark)
			{
				displays.clear();
				dark = true;
			}
			return;
		}
		dark = false;
		displays.submit(new Frame(snapshot.left, snapshot.right, peak, false));
	}

	private byte[] imageFor(Side side, boolean app)
	{
		Source source = settings.source(side);
		Metric metric = source.metric();
		if (metric != null)
		{
			return drawMetric(metric, settings.style(side), settings.icon(side), settings.peakLine(side));
		}
		switch (source)
		{
			case COMPACT:
				return CompactBars.render(fill(settings.compact(side, 0)), fill(settings.compact(side, 1)),
					animationSeconds());
			case APPS:
				return app ? appFrame.imageFor(side) : null;
			case CORES:
				return CoreHeatmap.render(new java.util.ArrayList<>(coreHistory));
			case MIRROR_NETWORK:
				return MirrorBars.render(mirrorFill(Metric.NETWORK_UP), mirrorFill(Metric.NETWORK_DOWN));
			case MIRROR_DISK:
				return MirrorBars.render(mirrorFill(Metric.DISK_WRITE), mirrorFill(Metric.DISK_READ));
			case GPU_SPLIT:
				return GpuSplit.render(settings.style(side), gpuCard(Metric.GPU_DISCRETE),
					gpuCard(Metric.GPU_INTEGRATED), animationSeconds());
			case CLOCK:
				return ClockFace.render(LocalTime.now(clock));
			case OFF:
			default:
				return null;
		}
	}

	/**
	 * The timer's picture for one side. The left module is the water; the right
	 * shows the time left, or drains too if the user chose water on both.
	 */
	private byte[] timerImage(CountdownTimer.State state, Side side)
	{
		boolean digitsSide = side == Side.RIGHT && settings.timerDigits();
		switch (state)
		{
			case RUNNING:
			case PAUSED:
				boolean paused = state == CountdownTimer.State.PAUSED;
				return digitsSide ? TimerFace.digits(countdown.remainingMs(), paused)
					: TimerFace.water(countdown.fractionLeft(), animationSeconds(), paused);
			case ENDING:
				return TimerFace.ending(settings.timerEnding(), countdown.msSinceFinished(), side);
			case DONE:
				return TimerFace.done(countdown.msSinceFinished() - CountdownTimer.ENDING_MS, side == Side.RIGHT);
			default:
				return new byte[Frame.PIXELS];
		}
	}

	/**
	 * Animation time, snapped to the nearest tick, so a timer that runs a little
	 * early or late never skips or repeats a step (rain falls one row per tick).
	 */
	private double animationSeconds()
	{
		return Math.round(clock.millis() / (double) TICK_MS) * TICK_MS / 1000.0;
	}

	/** Eased bar fill for a metric, or 0 when this computer has no such sensor. */
	private double fill(Metric metric)
	{
		Reading r = stats.read(metric);
		return r.available ? eased.getOrDefault(metric, r.fraction) : 0;
	}

	/** One graphics card for the split view, or "off" when it is asleep or missing. */
	private GpuSplit.Card gpuCard(Metric metric)
	{
		Reading r = stats.read(metric);
		if (!r.available || r.asleep)
		{
			return GpuSplit.Card.off();
		}
		return new GpuSplit.Card(fill(metric), r.digits, false,
			history(metric).newestFirst(GpuSplit.PANEL_ROWS - 1));
	}

	/** Take this second's sample of every reading. */
	private void sampleHistory()
	{
		for (Metric m : Metric.values())
		{
			Reading r = stats.read(m);
			history(m).add(r.available && !r.asleep ? r.fraction : Double.NaN);
		}
	}

	/** Take this half-second's per-thread loads for the heatmap. */
	private void sampleCores()
	{
		double[] loads = cores.get();
		if (loads == null || loads.length == 0)
		{
			return;
		}
		coreHistory.addFirst(loads.clone());
		while (coreHistory.size() > Frame.HEIGHT)
		{
			coreHistory.removeLast();
		}
	}

	/** Eased fill for one half of the mirrored bars, or -1 when there is no such reading. */
	private double mirrorFill(Metric metric)
	{
		Reading r = stats.read(metric);
		return r.available ? fill(metric) : -1;
	}

	private History history(Metric metric)
	{
		return histories.computeIfAbsent(metric, k -> new History());
	}

	/**
	 * One reading in the side's style. With the icon on, the bar is drawn
	 * shorter, under the reading's icon. With the peak line on, a dim line marks
	 * the highest value of the last half minute (not in the waterfall, which
	 * already shows its history).
	 */
	private byte[] drawMetric(Metric metric, Style style, boolean icon, boolean peakLine)
	{
		Reading r = stats.read(metric);
		double seconds = animationSeconds();
		int rows = icon ? BarLabel.BAR_ROWS : Frame.HEIGHT;
		double fill = fill(metric);
		byte[] img;
		switch (style)
		{
			case FLAMES:
				img = FlameBar.render(fill, seconds, rows);
				break;
			case RAIN:
				img = RainBar.render(fill, seconds, rows);
				break;
			case WATERFALL:
				img = WaterfallBar.render(r.available && !r.asleep ? fill : -1,
					history(metric).newestFirst(rows - 1), rows);
				break;
			case DASHBOARD:
			default:
				int digits = r.available ? r.digits : -1;
				img = icon ? DashMeter.renderShort(fill, digits, seconds, rows) : DashMeter.render(fill, digits, seconds);
				break;
		}
		if (peakLine && r.available && style != Style.WATERFALL)
		{
			double peak = BarLabel.peak(fill, history(metric).newestFirst(BarLabel.PEAK_SECONDS));
			if (BarLabel.showPeak(fill, peak))
			{
				switch (style)
				{
					case FLAMES:
						BarLabel.peakRow(img, (int) Math.round(FlameBar.top(peak, rows)));
						break;
					case RAIN:
						BarLabel.peakRow(img, (int) Math.round(RainBar.level(peak, rows)));
						break;
					default:
						DashMeter.markPeak(img, peak, rows);
						break;
				}
			}
		}
		if (icon)
		{
			img = BarLabel.belowIcon(img);
			BarLabel.drawIcon(img, metric);
		}
		return img;
	}

	/** A line about the newest heatmap row, for the window. */
	public String coresText()
	{
		double[] loads = cores.get();
		if (loads == null || loads.length == 0)
		{
			return "No per-core readings (Linux only)";
		}
		int busiest = 0;
		double sum = 0;
		for (int i = 0; i < loads.length; i++)
		{
			sum += loads[i];
			if (loads[i] > loads[busiest])
			{
				busiest = i;
			}
		}
		return String.format("%d threads in %d columns, average %d %%, busiest cpu%d at %d %%", loads.length,
			CoreHeatmap.columns(loads.length), Math.round(100 * sum / loads.length), busiest,
			Math.round(100 * loads[busiest]));
	}

	/** The latest reading for a metric, for the window. */
	public Reading reading(Metric metric)
	{
		return stats.read(metric);
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
