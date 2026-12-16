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
			return drawMetric(metric, settings.style(side));
		}
		switch (source)
		{
			case COMPACT:
				return CompactBars.render(fill(settings.compact(side, 0)), fill(settings.compact(side, 1)),
					animationSeconds());
			case APPS:
				return app ? appFrame.imageFor(side) : null;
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

	private History history(Metric metric)
	{
		return histories.computeIfAbsent(metric, k -> new History());
	}

	private byte[] drawMetric(Metric metric, Style style)
	{
		Reading r = stats.read(metric);
		double seconds = animationSeconds();
		switch (style)
		{
			case FLAMES:
				return FlameBar.render(fill(metric), seconds);
			case RAIN:
				return RainBar.render(fill(metric), seconds);
			case WATERFALL:
				return WaterfallBar.render(r.available && !r.asleep ? fill(metric) : -1,
					history(metric).newestFirst(Frame.HEIGHT - 1), Frame.HEIGHT);
			case DASHBOARD:
			default:
				return DashMeter.render(fill(metric), r.available ? r.digits : -1, seconds);
		}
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
