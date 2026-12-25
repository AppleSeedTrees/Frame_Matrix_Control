package com.appleseedtrees.framematrix;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
	/** Whether the screen is locked; set by the app, never locked in tests unless a test sets it. */
	private volatile java.util.function.BooleanSupplier locked = () -> false;
	/** Room light in lux, or -1 with no sensor. */
	private volatile java.util.function.DoubleSupplier lux = () -> -1;
	private final AmbientLight ambient = new AmbientLight();
	/** The latest XP drop from RuneLite, or null. */
	private volatile java.util.function.Supplier<GameAlerts.XpDrop> xpDrops = () -> null;
	/** "Show what's unusual" keeps a little state per side, so a pick holds for a while. */
	private final Map<Side, AutoMode> unusual = new EnumMap<>(Side.class);
	/** What auto mode is showing on each side, for the window. */
	private final Map<Side, Metric> autoShowing = new java.util.concurrent.ConcurrentHashMap<>();
	/** Animation play time: runs at the chosen speed, and changing the speed never makes it jump. */
	private double playSeconds;
	private long lastPlayTick = Long.MIN_VALUE;
	/** The brightest a lock-screen animation gets, so a dark room stays dark. */
	static final int LOCK_MAX = 150;
	/** The animations the user drew, so a side or the lock screen can play them. */
	private volatile AnimationLibrary library = new AnimationLibrary(null);

	public Compositor(DisplayManager displays, Settings settings, SystemStats stats, Clock clock)
	{
		this.displays = displays;
		this.settings = settings;
		this.stats = stats;
		this.clock = clock;
		this.countdown = new CountdownTimer(clock);
		this.alarm = new AlarmClock(clock);
	}

	/** Where the battery saver reads the charge: a percent while on battery, else -1. */
	public void setBattery(java.util.function.IntSupplier battery)
	{
		this.battery = battery;
	}

	/** Where drawn animations come from. */
	public void setLibrary(AnimationLibrary library)
	{
		this.library = library;
	}

	/** Where the lock setting learns whether the screen is locked. */
	public void setLocked(java.util.function.BooleanSupplier locked)
	{
		this.locked = locked;
	}

	/** Where "Follow room light" reads the light, in lux (-1 with no sensor). */
	public void setLux(java.util.function.DoubleSupplier lux)
	{
		this.lux = lux;
	}

	/** Where the XP drop pop-up learns of new XP. */
	public void setXpDrops(java.util.function.Supplier<GameAlerts.XpDrop> xpDrops)
	{
		this.xpDrops = xpDrops;
	}

	/** The reading auto mode is showing on a side, or null when the side isn't in auto mode. */
	public Metric autoShowing(Side side)
	{
		Source s = settings.source(side);
		return s == Source.AUTO_ROTATE || s == Source.AUTO_UNUSUAL ? autoShowing.get(side) : null;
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
		if (lastPlayTick != Long.MIN_VALUE)
		{
			// A long gap (the computer slept) counts as one tick, so nothing races to catch up.
			long dt = Math.max(0, Math.min(now - lastPlayTick, 1000));
			playSeconds += dt / 1000.0 * settings.animationSpeed() / 100.0;
		}
		lastPlayTick = now;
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
			LockAction lock = locked.getAsBoolean() ? settings.lockAction() : LockAction.KEEP;
			if (lock == LockAction.BLANK || saving == BatterySaver.BLANK)
			{
				// Turned off on lock or low battery; a timer the user started still shows.
				left = null;
				right = null;
			}
			else if (lock.animates())
			{
				Playable animation = library.resolve(settings.lockAnimationKey());
				// A drawn animation that was deleted falls back to Breathing, so a locked screen never goes blank by surprise.
				if (animation == null)
				{
					animation = Animation.BREATHING;
				}
				left = dim(animation.render(playSeconds, Side.LEFT), LOCK_MAX);
				right = dim(animation.render(playSeconds, Side.RIGHT), LOCK_MAX);
			}
			else
			{
				left = imageFor(Side.LEFT, app);
				right = imageFor(Side.RIGHT, app);
				left = gameAlerts(Side.LEFT, left, now);
				right = gameAlerts(Side.RIGHT, right, now);
			}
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
		// The clock alarm, over everything else (a lock or a low battery included), since it should wake you.
		if (now >= identifyUntil)
		{
			if (alarm.check(settings.alarmOn(), settings.alarmTime(), settings.alarmRepeat())
				&& settings.alarmRepeat() == AlarmRepeat.ONCE)
			{
				settings.setAlarmOn(false);
			}
			AlarmClock.State alarmState = alarm.state();
			if (alarmState == AlarmClock.State.RINGING)
			{
				left = alarmImage(Side.LEFT);
				right = alarmImage(Side.RIGHT);
			}
			else if (alarmState == AlarmClock.State.FADING)
			{
				double k = alarm.fadeProgress();
				left = TimerFace.blend(alarmImage(Side.LEFT), left == null ? new byte[Frame.PIXELS] : left, k);
				right = TimerFace.blend(alarmImage(Side.RIGHT), right == null ? new byte[Frame.PIXELS] : right, k);
			}
		}
		updateSound();
		int peak = Settings.peakFor(settings.brightness());
		double light = ambient.step(lux.getAsDouble(), settings.followLight());
		if (light < 1)
		{
			peak = Math.max(Shading.DEFAULT_FLOOR, (int) Math.round(peak * light));
		}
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
			return drawMetric(metric, settings.style(side), settings.icon(side), settings.peakLine(side), side);
		}
		switch (source)
		{
			case COMPACT:
				return CompactBars.render(fill(settings.compact(side, 0)), fill(settings.compact(side, 1)),
					animationSeconds());
			case APPS:
				return app ? appFrame.imageFor(side) : null;
			case AUTO_ROTATE:
			case AUTO_UNUSUAL:
				Metric pick = source == Source.AUTO_ROTATE
					? AutoMode.rotate(clock.millis(), side, settings.autoSeconds(), stats::read)
					: unusual.computeIfAbsent(side, k -> new AutoMode()).unusual(clock.millis(), stats::read, battery);
				autoShowing.put(side, pick);
				// Auto mode always shows the icon, since the reading changes under you.
				return drawMetric(pick, settings.style(side), true, settings.peakLine(side), side);
			case CORES:
				return CoreHeatmap.render(new java.util.ArrayList<>(coreHistory));
			case MIRROR_NETWORK:
				return MirrorBars.render(mirrorFill(Metric.NETWORK_UP), mirrorFill(Metric.NETWORK_DOWN));
			case MIRROR_DISK:
				return MirrorBars.render(mirrorFill(Metric.DISK_WRITE), mirrorFill(Metric.DISK_READ));
			case GPU_SPLIT:
				return GpuSplit.render(settings.style(side), gpuCard(Metric.GPU_DISCRETE),
					gpuCard(Metric.GPU_INTEGRATED), animationSeconds(), playSeconds);
			case ANIMATION:
				Playable animation = library.resolve(settings.animationKey(side));
				return animation == null ? null : animation.render(playSeconds, side);
			case CLOCK:
			{
				LocalDateTime now = LocalDateTime.now(clock);
				ClockStyle clockStyle = settings.clockStyle(side);
				return Clocks.render(clockStyle, now, side, clockStyle.usesSun() ? sunToday(now.toLocalDate()) : null);
			}
			case WEATHER:
				return WeatherFaces.render(settings.weatherStyle(side), weather.get(), playSeconds, side);
			case DATE:
				return DateFaces.render(settings.dateStyle(side), LocalDate.now(clock), clock.millis() % 1000 < 500);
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
				if (digitsSide)
				{
					return TimerFace.digits(countdown.remainingMs(), paused);
				}
				TimerStyle style = settings.timerStyle();
				if (style == TimerStyle.WATER)
				{
					return TimerFace.water(countdown.fractionLeft(), animationSeconds(), paused);
				}
				double duration = countdown.durationMs() / 1000.0;
				return TimerBars.countdown(style, countdown.fractionLeft(),
					duration - countdown.remainingMs() / 1000.0, duration, paused, side);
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
	/**
	 * Time the animations have played, from 0 when the app started. The animated
	 * and drawn bars use this rather than the clock: their noise and random picks
	 * need small numbers, and the clock's billions of seconds break them.
	 */
	double playSeconds()
	{
		return playSeconds;
	}

	private SunTimes sun;
	private String sunKey;
	private final AlarmClock alarm;
	private SoundOutput sound = SoundOutput.SILENT;
	/** What is playing now, so a sound only starts or stops when that changes. */
	private AlarmSound playing;

	/** Where the timer's and the alarm's sounds go. */
	public void setSound(SoundOutput output)
	{
		this.sound = output;
	}

	public AlarmClock alarm()
	{
		return alarm;
	}

	/** A line about the sound device, for the window. */
	public String soundStatus()
	{
		return sound instanceof SoundPlayer ? ((SoundPlayer) sound).status() : " ";
	}

	/** Play a sound once, for the window's Play button; the next tick's own sound wins over it. */
	public void previewSound(AlarmSound choice, TimerEnding ending)
	{
		AlarmSound s = choice.resolve(ending);
		if (s == null)
		{
			sound.stop();
		}
		else
		{
			sound.play(s, false);
		}
	}

	/**
	 * The sound this moment wants: the alarm's while it rings, the timer's while
	 * its ending plays, otherwise none.
	 */
	AlarmSound wantedSound()
	{
		if (alarm.state() == AlarmClock.State.RINGING)
		{
			return settings.alarmSound().resolve(settings.alarmEnding());
		}
		if (countdown.state() == CountdownTimer.State.ENDING)
		{
			return settings.timerSound().resolve(settings.timerEnding());
		}
		return null;
	}

	private void updateSound()
	{
		AlarmSound want = wantedSound();
		if (want == playing)
		{
			return;
		}
		playing = want;
		if (want == null)
		{
			sound.stop();
		}
		else
		{
			sound.play(want, true);
		}
	}

	/** The alarm's picture: its ending, played again and again while it rings. */
	private byte[] alarmImage(Side side)
	{
		long ms = Math.max(0, alarm.msRinging());
		return TimerFace.ending(settings.alarmEnding(), ms % CountdownTimer.ENDING_MS, side);
	}
	private java.util.function.Supplier<Weather> weather = () -> null;
	private java.util.function.Supplier<String> weatherStatus = () -> " ";

	/** Where the forecast comes from; without one the weather shows no forecast. */
	public void setWeather(java.util.function.Supplier<Weather> latest, java.util.function.Supplier<String> status)
	{
		this.weather = latest;
		this.weatherStatus = status;
	}

	/** Whether a module shows the weather or a sun clock, so the forecast is worth reading. */
	public boolean usesWeather()
	{
		for (Side side : Side.values())
		{
			Source s = settings.source(side);
			if (s == Source.WEATHER || (s == Source.CLOCK && settings.clockStyle(side).usesSun()))
			{
				return true;
			}
		}
		return false;
	}

	/** A line for the window about the forecast. */
	public String weatherStatus()
	{
		return weatherStatus.get();
	}

	/** A line for the window about today's sunrise and sunset, and where they came from. */
	public String sunText()
	{
		LocalDate today = LocalDate.now(clock);
		SunTimes s = sunToday(today);
		if (!s.normal())
		{
			return s.up() ? "The sun stays up all day" : "The sun stays down all day";
		}
		return String.format("Sunrise %s, sunset %s (%s)", hhmm(s.rise()), hhmm(s.set()),
			fromForecast(today) != null ? "Open-Meteo" : "worked out here");
	}

	private static String hhmm(double hour)
	{
		int minutes = (int) Math.round(hour * 60) % (24 * 60);
		return String.format("%d:%02d", minutes / 60, minutes % 60);
	}

	/** Today's sunrise and sunset from the forecast, when it has them for this date. */
	private SunTimes fromForecast(LocalDate date)
	{
		Weather w = weather.get();
		if (w == null || w.sunrise() == null || w.sunset() == null
			|| !w.sunrise().toLocalDate().equals(date) || !w.sunset().toLocalDate().equals(date))
		{
			return null;
		}
		return new SunTimes(hour(w.sunrise().toLocalTime()), hour(w.sunset().toLocalTime()), true);
	}

	private static double hour(java.time.LocalTime t)
	{
		return t.getHour() + t.getMinute() / 60.0 + t.getSecond() / 3600.0;
	}

	/** Today's sunrise and sunset where the user is, worked out once a day (or when the place changes). */
	private SunTimes sunToday(LocalDate date)
	{
		// Open-Meteo's times when the forecast has today; worked out here when offline.
		SunTimes forecast = fromForecast(date);
		if (forecast != null)
		{
			return forecast;
		}
		Instant now = clock.instant();
		ZoneId zone = clock.getZone();
		ZoneOffset offset = zone.getRules().getOffset(now);
		double[] place = place(settings.latitude(), settings.longitude(), zone.getRules().getStandardOffset(now));
		String key = date + " " + place[0] + " " + place[1] + " " + offset;
		if (!key.equals(sunKey))
		{
			sun = SunTimes.on(date, place[0], place[1], offset);
			sunKey = key;
		}
		return sun;
	}

	/**
	 * The place for sunrise and sunset: the user's, or a guess from the time
	 * zone (its standard offset gives the longitude; the latitude is taken as 45
	 * degrees north, about the middle of where most people live).
	 */
	static double[] place(double latitude, double longitude, ZoneOffset standard)
	{
		if (Double.isFinite(latitude) && Double.isFinite(longitude))
		{
			return new double[] {latitude, longitude};
		}
		return new double[] {45, standard.getTotalSeconds() / 3600.0 * 15};
	}

	private double animationSeconds()
	{
		return Math.round(clock.millis() / (double) TICK_MS) * TICK_MS / 1000.0;
	}

	/** Scale a picture's levels so its brightest possible pixel is {@code max}. */
	static byte[] dim(byte[] img, int max)
	{
		byte[] out = new byte[img.length];
		for (int i = 0; i < img.length; i++)
		{
			out[i] = (byte) Math.round((img[i] & 0xFF) * max / 255.0);
		}
		return out;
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

	/**
	 * RuneLite extras over one side: the XP drop pop-up on the sides showing a
	 * RuneLite reading (or the right side when neither does), and the warning
	 * edge on both sides while Hitpoints or Prayer is low.
	 */
	private byte[] gameAlerts(Side side, byte[] img, long now)
	{
		GameAlerts.XpDrop drop = settings.xpDrops() ? xpDrops.get() : null;
		if (drop != null && now - drop.at >= 0 && now - drop.at < GameAlerts.DROP_MS && dropSide(side))
		{
			img = GameAlerts.xpDrop(img, drop.amount, drop.skill, now - drop.at);
		}
		int warn = settings.warnPercent();
		if (warn > 0)
		{
			boolean lowHp = low(Metric.HITPOINTS, warn);
			boolean lowPrayer = low(Metric.PRAYER, warn);
			if (lowHp || lowPrayer)
			{
				img = img == null ? new byte[Frame.PIXELS] : img.clone();
				GameAlerts.pulse(img, animationSeconds(), lowHp, lowPrayer);
			}
		}
		return img;
	}

	private boolean low(Metric metric, int percent)
	{
		Reading r = stats.read(metric);
		return r.available && r.fraction * 100 < percent;
	}

	/** True when this side shows XP drops: it shows a RuneLite reading, or neither side does and it is the right. */
	private boolean dropSide(Side side)
	{
		boolean leftGame = showsGame(Side.LEFT);
		boolean rightGame = showsGame(Side.RIGHT);
		if (!leftGame && !rightGame)
		{
			return side == Side.RIGHT;
		}
		return side == Side.LEFT ? leftGame : rightGame;
	}

	/**
	 * True when anything uses RuneLite's readings: a side shows one (also in the
	 * compact view), or XP drops or the low Hitpoints or Prayer warning are on.
	 */
	public boolean usesGame()
	{
		if (settings.xpDrops() || settings.warnPercent() > 0)
		{
			return true;
		}
		for (Side side : Side.values())
		{
			if (showsGame(side) || (settings.source(side) == Source.COMPACT
				&& (settings.compact(side, 0).isGame() || settings.compact(side, 1).isGame())))
			{
				return true;
			}
		}
		return false;
	}

	private boolean showsGame(Side side)
	{
		Source s = settings.source(side);
		return s == Source.APPS || (s.metric() != null && s.metric().isGame());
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
	private byte[] drawMetric(Metric metric, Style style, boolean icon, boolean peakLine, Side side)
	{
		Reading r = stats.read(metric);
		double seconds = animationSeconds();
		int rows = icon ? BarLabel.BAR_ROWS : Frame.HEIGHT;
		double fill = fill(metric);
		byte[] img;
		switch (style)
		{
			case HELIX:
			case CLOUDS:
			case STRIPES:
			case PLASMA:
			case WAVES:
				img = AnimatedBar.render(style.animation(), fill, playSeconds, side, rows);
				break;
			case FIZZ:
			case LIGHTNING:
			case EQUALIZER:
			case STARFIELD:
			case VINE:
				img = ExtraBars.render(style, fill, playSeconds, side, rows);
				break;
			case PILLAR:
			case SEGMENTS:
			case THERMOMETER:
			case GLASS_TUBE:
			case GRADIENT:
			case BRICKS:
			case DOTS:
			case ZONES:
			case COLUMN_3D:
			case TOWER:
				img = StaticBars.render(style, fill, rows);
				break;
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
				// Only readings where near full means trouble blink; full Hitpoints or battery is good news.
				boolean warn = metric.blinksWhenHigh();
				img = icon ? DashMeter.renderShort(fill, digits, seconds, rows, warn) : DashMeter.render(fill, digits, seconds, warn);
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
					case HELIX:
					case CLOUDS:
					case STRIPES:
					case PLASMA:
					case WAVES:
					case FIZZ:
					case LIGHTNING:
					case EQUALIZER:
					case STARFIELD:
					case VINE:
					case PILLAR:
					case SEGMENTS:
					case THERMOMETER:
					case GLASS_TUBE:
					case GRADIENT:
					case BRICKS:
					case DOTS:
					case ZONES:
					case COLUMN_3D:
					case TOWER:
						BarLabel.peakRow(img, (int) Math.floor(AnimatedBar.top(peak, rows)));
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
