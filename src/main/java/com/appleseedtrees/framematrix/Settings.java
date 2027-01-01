package com.appleseedtrees.framematrix;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The choices made in the window: what each side shows and how bright it is.
 * Saved next to the side map in the app's config folder.
 */
public final class Settings
{
	private static final Logger log = Logger.getLogger(Settings.class.getName());

	/** Brightness slider default. 48 % gives peak 51, the level Jay picked on real hardware. */
	public static final int DEFAULT_BRIGHTNESS = 48;

	private final Path file;
	private boolean savingPaused;
	private boolean unsaved;
	private final Map<Side, Source> sources = new EnumMap<>(Side.class);
	private final Map<Side, Style> styles = new EnumMap<>(Side.class);
	/** Per side: an icon at the top of the bar, and a line at the last half minute's peak. */
	private final Map<Side, Boolean> icons = new EnumMap<>(Side.class);
	private final Map<Side, Boolean> peakLines = new EnumMap<>(Side.class);
	/** The two readings each side shows in the compact view. */
	private final Map<Side, Metric[]> compact = new EnumMap<>(Side.class);
	private int brightness = DEFAULT_BRIGHTNESS;
	/** Contrast slider, 0..100. 0 keeps the original curve; higher pushes dim pixels darker. */
	private int contrast;
	/** The ESP32 XP Tracker plugin's "Server Port" setting; 8080 is its default. */
	public static final int DEFAULT_GAME_PORT = 8080;
	private int gamePort = DEFAULT_GAME_PORT;
	/** The countdown timer: how it ends, the last length used, and whether the right module shows the time. */
	private TimerEnding timerEnding = TimerEnding.RIPPLES;
	private TimerStyle timerStyle = TimerStyle.WATER;
	public static final int DEFAULT_TIMER_MINUTES = 25;
	private int timerMinutes = DEFAULT_TIMER_MINUTES;
	private boolean timerDigits = true;
	/** On battery at or below {@link #batteryLevel}: dim or turn off the modules. */
	private BatterySaver batterySaver = BatterySaver.OFF;
	public static final int DEFAULT_BATTERY_LEVEL = 20;
	private int batteryLevel = DEFAULT_BATTERY_LEVEL;
	/** What the modules do while the screen is locked. */
	private LockAction lockAction = LockAction.KEEP;
	/** The animation the screen lock plays, and the one each side plays when it shows "Animations". */
	/** Saved as a key: a built-in animation's name, or "custom:" and the name of one the user drew. */
	private String lockAnimation = key(Animation.BREATHING);
	private final Map<Side, String> animations = new EnumMap<>(Side.class);
	/** How each side's clock and date look when it shows one. */
	private final Map<Side, ClockStyle> clockStyles = new EnumMap<>(Side.class);
	private final Map<Side, DateStyle> dateStyles = new EnumMap<>(Side.class);
	private final Map<Side, WeatherStyle> weatherStyles = new EnumMap<>(Side.class);
	/** The clock alarm: on or off, when, on which days, how it looks and sounds. */
	private boolean alarmOn;
	private java.time.LocalTime alarmTime = java.time.LocalTime.of(7, 0);
	private AlarmRepeat alarmRepeat = AlarmRepeat.WEEKDAYS;
	private TimerEnding alarmEnding = TimerEnding.SWELL;
	private AlarmSound alarmSound = AlarmSound.MATCH;
	/** The sound when the timer reaches zero. */
	private AlarmSound timerSound = AlarmSound.CHIME;
	/** How loud the timer and alarm sounds are, 0..100. */
	private int soundVolume = 60;
	/** Whether the weather shows degrees Fahrenheit instead of Celsius. */
	private boolean fahrenheit;
	private String mapTiles = MapTiles.DEFAULT_URL;
	/** Where the sun clocks work out sunrise and sunset; NaN until the user sets it, so the app guesses from the time zone. */
	private double latitude = Double.NaN;
	private double longitude = Double.NaN;
	/** The place's name as the user picked it from a search, such as "Lyon, France"; empty for typed numbers. */
	private String placeName = "";
	/** How fast every animation plays, as a percent of normal. */
	public static final int DEFAULT_ANIMATION_SPEED = 100;
	public static final int MIN_ANIMATION_SPEED = 25;
	public static final int MAX_ANIMATION_SPEED = 300;
	private int animationSpeed = DEFAULT_ANIMATION_SPEED;
	/** Dim with the room's light, from the ambient light sensor. */
	private boolean followLight;
	/** Seconds each reading shows in "Auto: rotate readings". */
	public static final int DEFAULT_AUTO_SECONDS = 10;
	private int autoSeconds = DEFAULT_AUTO_SECONDS;
	/** RuneLite extras: the XP drop pop-up, and the warning edge below this Hitpoints or Prayer percent (0 is off). */
	private boolean xpDrops = true;
	public static final int DEFAULT_WARN_PERCENT = 25;
	private int warnPercent = DEFAULT_WARN_PERCENT;

	public Settings(Path file)
	{
		this.file = file;
		Properties p = new Properties();
		if (file != null && Files.isRegularFile(file))
		{
			try (InputStream in = Files.newInputStream(file))
			{
				p.load(in);
			}
			catch (IOException e)
			{
				log.log(Level.WARNING, "Could not read " + file + ", using defaults", e);
			}
		}
		for (Side side : Side.values())
		{
			Source source = Source.parse(p.getProperty(side.label() + ".source"), Source.APPS);
			sources.put(side, source);
			// Before styles existed, CPU always showed flames and memory a dashboard.
			Style fallback = source == Source.CPU ? Style.FLAMES : Style.DASHBOARD;
			styles.put(side, Style.parse(p.getProperty(side.label() + ".style"), fallback));
			icons.put(side, "true".equalsIgnoreCase(p.getProperty(side.label() + ".icon", "false").trim()));
			peakLines.put(side, "true".equalsIgnoreCase(p.getProperty(side.label() + ".peak", "false").trim()));
			compact.put(side, parseCompact(p.getProperty(side.label() + ".compact"), side));
			animations.put(side, animationKey(p.getProperty(side.label() + ".animation"),
				side == Side.LEFT ? Animation.WAVES : Animation.RAIN));
			clockStyles.put(side, ClockStyle.parse(p.getProperty(side.label() + ".clock"), ClockStyle.SMALL_DIGITS));
			dateStyles.put(side, DateStyle.parse(p.getProperty(side.label() + ".date"), DateStyle.DAY_OVER_MONTH));
			weatherStyles.put(side, WeatherStyle.parse(p.getProperty(side.label() + ".weather"), WeatherStyle.TEMPERATURE));
		}
		fahrenheit = "fahrenheit".equalsIgnoreCase(p.getProperty("weather.unit", "celsius").trim());
		mapTiles = MapTiles.cleanUrl(p.getProperty("map.tiles", MapTiles.DEFAULT_URL));
		alarmOn = "true".equalsIgnoreCase(p.getProperty("alarm.on", "false").trim());
		try
		{
			alarmTime = java.time.LocalTime.parse(p.getProperty("alarm.time", "07:00").trim()).withSecond(0).withNano(0);
		}
		catch (java.time.format.DateTimeParseException e)
		{
			alarmTime = java.time.LocalTime.of(7, 0);
		}
		alarmRepeat = AlarmRepeat.parse(p.getProperty("alarm.repeat"), AlarmRepeat.WEEKDAYS);
		alarmEnding = TimerEnding.parse(p.getProperty("alarm.ending"), TimerEnding.SWELL);
		alarmSound = AlarmSound.parse(p.getProperty("alarm.sound"), AlarmSound.MATCH);
		timerSound = AlarmSound.parse(p.getProperty("timer.sound"), AlarmSound.CHIME);
		soundVolume = clamp(intProperty(p, "sound.volume", 60), 0, 100);
		latitude = coordinate(p.getProperty("sun.latitude"), 90);
		longitude = coordinate(p.getProperty("sun.longitude"), 180);
		placeName = Double.isFinite(latitude) && Double.isFinite(longitude) ? p.getProperty("sun.place", "").trim() : "";
		try
		{
			brightness = clampBrightness(Integer.parseInt(p.getProperty("brightness", "" + DEFAULT_BRIGHTNESS).trim()));
		}
		catch (NumberFormatException e)
		{
			brightness = DEFAULT_BRIGHTNESS;
		}
		try
		{
			contrast = Math.max(0, Math.min(100, Integer.parseInt(p.getProperty("contrast", "0").trim())));
		}
		catch (NumberFormatException e)
		{
			contrast = 0;
		}
		try
		{
			gamePort = clampPort(Integer.parseInt(p.getProperty("runelite.port", "" + DEFAULT_GAME_PORT).trim()));
		}
		catch (NumberFormatException e)
		{
			gamePort = DEFAULT_GAME_PORT;
		}
		timerEnding = TimerEnding.parse(p.getProperty("timer.ending"), TimerEnding.RIPPLES);
		timerStyle = TimerStyle.parse(p.getProperty("timer.style"), TimerStyle.WATER);
		try
		{
			timerMinutes = clampMinutes(Integer.parseInt(p.getProperty("timer.minutes", "" + DEFAULT_TIMER_MINUTES).trim()));
		}
		catch (NumberFormatException e)
		{
			timerMinutes = DEFAULT_TIMER_MINUTES;
		}
		timerDigits = !"false".equalsIgnoreCase(p.getProperty("timer.digits", "true").trim());
		batterySaver = BatterySaver.parse(p.getProperty("battery.saver"), BatterySaver.OFF);
		String lockValue = p.getProperty("lock.action");
		lockAction = LockAction.parse(lockValue, LockAction.KEEP);
		// Older settings named the animation as the lock action; Fractal has gone, so it becomes Waves.
		Animation oldLock = "fractal".equalsIgnoreCase(lockValue == null ? "" : lockValue.trim())
			? Animation.WAVES : Animation.parse(lockValue, Animation.BREATHING);
		lockAnimation = animationKey(p.getProperty("lock.animation"), oldLock);
		animationSpeed = clamp(intProperty(p, "animation.speed", DEFAULT_ANIMATION_SPEED),
			MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED);
		followLight = "true".equalsIgnoreCase(p.getProperty("light.follow", "false").trim());
		autoSeconds = clamp(intProperty(p, "auto.seconds", DEFAULT_AUTO_SECONDS), 3, 120);
		xpDrops = !"false".equalsIgnoreCase(p.getProperty("runelite.xpdrops", "true").trim());
		warnPercent = clamp(intProperty(p, "runelite.warn", DEFAULT_WARN_PERCENT), 0, 90);
		try
		{
			batteryLevel = clampBatteryLevel(Integer.parseInt(p.getProperty("battery.level", "" + DEFAULT_BATTERY_LEVEL).trim()));
		}
		catch (NumberFormatException e)
		{
			batteryLevel = DEFAULT_BATTERY_LEVEL;
		}
	}

	/** A saved latitude or longitude, or NaN when it is missing, not a number or out of range. */
	static double coordinate(String value, double limit)
	{
		if (value == null || value.isBlank())
		{
			return Double.NaN;
		}
		try
		{
			double v = Double.parseDouble(value.trim().replace(',', '.'));
			return Double.isFinite(v) && Math.abs(v) <= limit ? v : Double.NaN;
		}
		catch (NumberFormatException e)
		{
			return Double.NaN;
		}
	}

	private static int intProperty(Properties p, String key, int fallback)
	{
		try
		{
			return Integer.parseInt(p.getProperty(key, "" + fallback).trim());
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}

	public synchronized LockAction lockAction()
	{
		return lockAction;
	}

	/** A built-in animation's key, as settings save it. */
	static String key(Animation a)
	{
		return a.name().toLowerCase();
	}

	/** A saved key, checked: a known built-in, or any drawn animation's key. */
	private static String animationKey(String value, Animation fallback)
	{
		if (value != null && value.trim().startsWith(AnimationLibrary.KEY_PREFIX))
		{
			return value.trim();
		}
		return key(Animation.parse(value, fallback));
	}

	/** The built-in animation the screen lock plays, or null when it plays one the user drew. */
	public synchronized Animation lockAnimation()
	{
		return Animation.parse(lockAnimation, null);
	}

	public synchronized void setLockAnimation(Animation animation)
	{
		setLockAnimationKey(key(animation));
	}

	public synchronized String lockAnimationKey()
	{
		return lockAnimation;
	}

	public synchronized void setLockAnimationKey(String key)
	{
		lockAnimation = key;
		save();
	}

	/** The built-in animation this side plays when its source is {@link Source#ANIMATION}, or null for a drawn one. */
	public synchronized Animation animation(Side side)
	{
		return Animation.parse(animations.get(side), null);
	}

	public synchronized void setAnimation(Side side, Animation animation)
	{
		setAnimationKey(side, key(animation));
	}

	/** What this side plays: a built-in animation's key, or "custom:" and a drawn one's name. */
	public synchronized String animationKey(Side side)
	{
		return animations.get(side);
	}

	public synchronized void setAnimationKey(Side side, String key)
	{
		animations.put(side, key);
		save();
	}

	public synchronized int animationSpeed()
	{
		return animationSpeed;
	}

	public synchronized void setAnimationSpeed(int percent)
	{
		animationSpeed = clamp(percent, MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED);
		save();
	}

	public synchronized void setLockAction(LockAction action)
	{
		lockAction = action;
		save();
	}

	public synchronized boolean followLight()
	{
		return followLight;
	}

	public synchronized void setFollowLight(boolean on)
	{
		followLight = on;
		save();
	}

	public synchronized int autoSeconds()
	{
		return autoSeconds;
	}

	public synchronized void setAutoSeconds(int seconds)
	{
		autoSeconds = clamp(seconds, 3, 120);
		save();
	}

	public synchronized boolean xpDrops()
	{
		return xpDrops;
	}

	public synchronized void setXpDrops(boolean on)
	{
		xpDrops = on;
		save();
	}

	/** Hitpoints or Prayer below this percent pulses the edge of the modules; 0 turns it off. */
	public synchronized int warnPercent()
	{
		return warnPercent;
	}

	public synchronized void setWarnPercent(int percent)
	{
		warnPercent = clamp(percent, 0, 90);
		save();
	}

	/** What the modules do on battery at or below {@link #batteryLevel()}. */
	public synchronized BatterySaver batterySaver()
	{
		return batterySaver;
	}

	public synchronized void setBatterySaver(BatterySaver saver)
	{
		batterySaver = saver;
		save();
	}

	/** Battery charge, in percent, at or below which the battery saver acts. */
	public synchronized int batteryLevel()
	{
		return batteryLevel;
	}

	public synchronized void setBatteryLevel(int level)
	{
		batteryLevel = clampBatteryLevel(level);
		save();
	}

	private static int clampBatteryLevel(int level)
	{
		return Math.max(5, Math.min(100, level));
	}

	/** The animation the timer plays when it reaches zero. */
	public synchronized TimerEnding timerEnding()
	{
		return timerEnding;
	}

	public synchronized void setTimerEnding(TimerEnding ending)
	{
		timerEnding = ending;
		save();
	}

	/** What the timer drains while it runs. */
	public synchronized TimerStyle timerStyle()
	{
		return timerStyle;
	}

	public synchronized void setTimerStyle(TimerStyle style)
	{
		timerStyle = style;
		save();
	}

	/** The timer length last used in the window, in minutes. */
	public synchronized int timerMinutes()
	{
		return timerMinutes;
	}

	public synchronized void setTimerMinutes(int minutes)
	{
		timerMinutes = clampMinutes(minutes);
		save();
	}

	private static int clampMinutes(int minutes)
	{
		return Math.max(1, Math.min(99, minutes));
	}

	/** True: the right module shows minutes over seconds. False: both modules drain together. */
	public synchronized boolean timerDigits()
	{
		return timerDigits;
	}

	public synchronized void setTimerDigits(boolean digits)
	{
		timerDigits = digits;
		save();
	}

	/** Port of the RuneLite ESP32 XP Tracker plugin's local web server. */
	public synchronized int gamePort()
	{
		return gamePort;
	}

	public synchronized void setGamePort(int port)
	{
		gamePort = clampPort(port);
		save();
	}

	private static int clampPort(int port)
	{
		return Math.max(1, Math.min(65535, port));
	}

	public static Path defaultFile()
	{
		return SideMap.defaultFile().resolveSibling("settings.properties");
	}

	public synchronized Source source(Side side)
	{
		return sources.get(side);
	}

	public synchronized void setSource(Side side, Source source)
	{
		sources.put(side, source);
		save();
	}

	public synchronized Style style(Side side)
	{
		return styles.get(side);
	}

	/** Whether this side's bar has its reading's icon at the top. */
	public synchronized boolean icon(Side side)
	{
		return icons.get(side);
	}

	public synchronized void setIcon(Side side, boolean on)
	{
		icons.put(side, on);
		save();
	}

	/** Whether this side marks the highest value of the last half minute. */
	public synchronized boolean peakLine(Side side)
	{
		return peakLines.get(side);
	}

	public synchronized void setPeakLine(Side side, boolean on)
	{
		peakLines.put(side, on);
		save();
	}

	public synchronized void setStyle(Side side, Style style)
	{
		styles.put(side, style);
		save();
	}

	/** How this side's clock looks when its source is {@link Source#CLOCK}. */
	public synchronized ClockStyle clockStyle(Side side)
	{
		return clockStyles.get(side);
	}

	public synchronized void setClockStyle(Side side, ClockStyle style)
	{
		clockStyles.put(side, style);
		save();
	}

	/** How this side's date looks when its source is {@link Source#DATE}. */
	public synchronized DateStyle dateStyle(Side side)
	{
		return dateStyles.get(side);
	}

	public synchronized void setDateStyle(Side side, DateStyle style)
	{
		dateStyles.put(side, style);
		save();
	}

	/** How this side's weather looks when its source is {@link Source#WEATHER}. */
	public synchronized WeatherStyle weatherStyle(Side side)
	{
		return weatherStyles.get(side);
	}

	public synchronized void setWeatherStyle(Side side, WeatherStyle style)
	{
		weatherStyles.put(side, style);
		save();
	}

	public synchronized boolean alarmOn()
	{
		return alarmOn;
	}

	public synchronized void setAlarmOn(boolean on)
	{
		alarmOn = on;
		save();
	}

	public synchronized java.time.LocalTime alarmTime()
	{
		return alarmTime;
	}

	public synchronized void setAlarmTime(java.time.LocalTime time)
	{
		alarmTime = time.withSecond(0).withNano(0);
		save();
	}

	public synchronized AlarmRepeat alarmRepeat()
	{
		return alarmRepeat;
	}

	public synchronized void setAlarmRepeat(AlarmRepeat repeat)
	{
		alarmRepeat = repeat;
		save();
	}

	public synchronized TimerEnding alarmEnding()
	{
		return alarmEnding;
	}

	public synchronized void setAlarmEnding(TimerEnding ending)
	{
		alarmEnding = ending;
		save();
	}

	public synchronized AlarmSound alarmSound()
	{
		return alarmSound;
	}

	public synchronized void setAlarmSound(AlarmSound sound)
	{
		alarmSound = sound;
		save();
	}

	public synchronized AlarmSound timerSound()
	{
		return timerSound;
	}

	public synchronized void setTimerSound(AlarmSound sound)
	{
		timerSound = sound;
		save();
	}

	public synchronized int soundVolume()
	{
		return soundVolume;
	}

	public synchronized void setSoundVolume(int volume)
	{
		soundVolume = clamp(volume, 0, 100);
		save();
	}

	public synchronized boolean fahrenheit()
	{
		return fahrenheit;
	}

	public synchronized void setFahrenheit(boolean on)
	{
		fahrenheit = on;
		save();
	}

	/** Where the user is, as {latitude, longitude}; NaN for both until they type them. */
	public synchronized double[] place()
	{
		return new double[] {latitude, longitude};
	}

	/** The latitude the sun clocks use, or NaN when the user hasn't set one. */
	public synchronized double latitude()
	{
		return latitude;
	}

	/** The longitude the sun clocks use, east positive, or NaN when the user hasn't set one. */
	public synchronized double longitude()
	{
		return longitude;
	}

	/** Set where the sun clocks work out sunrise and sunset; NaN for either clears both, so the app guesses again. */
	public synchronized void setLocation(double lat, double lon)
	{
		setLocation(lat, lon, "");
	}

	/** Set the place with the name a search gave it, shown in the window. */
	public synchronized void setLocation(double lat, double lon, String name)
	{
		boolean ok = Double.isFinite(lat) && Double.isFinite(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
		latitude = ok ? lat : Double.NaN;
		longitude = ok ? lon : Double.NaN;
		placeName = ok && name != null ? name.trim() : "";
		save();
	}

	/** The map tiles' address, with {z}, {x} and {y}; OpenStreetMap's unless map.tiles in the settings file says otherwise. */
	public synchronized String mapTiles()
	{
		return mapTiles;
	}

	/** The place's name from a search, or empty. */
	public synchronized String placeName()
	{
		return placeName;
	}

	/** The reading in compact bar {@code slot} (0 = left bar, 1 = right bar). */
	public synchronized Metric compact(Side side, int slot)
	{
		return compact.get(side)[slot];
	}

	public synchronized void setCompact(Side side, int slot, Metric metric)
	{
		compact.get(side)[slot] = metric;
		save();
	}

	private static Metric[] parseCompact(String value, Side side)
	{
		Metric[] out = side == Side.LEFT
			? new Metric[]{Metric.CPU, Metric.MEMORY}
			: new Metric[]{Metric.TEMPERATURE, Metric.FAN};
		if (value == null)
		{
			return out;
		}
		String[] parts = value.split(",");
		for (int i = 0; i < Math.min(2, parts.length); i++)
		{
			try
			{
				out[i] = Metric.valueOf(parts[i].trim().toUpperCase());
			}
			catch (IllegalArgumentException e)
			{
				// keep the default
			}
		}
		return out;
	}

	/** Brightness slider position, 1..100. */
	public synchronized int brightness()
	{
		return brightness;
	}

	public synchronized void setBrightness(int value)
	{
		brightness = clampBrightness(value);
		save();
	}

	/** Contrast slider position, 0..100. */
	public synchronized int contrast()
	{
		return contrast;
	}

	public synchronized void setContrast(int value)
	{
		contrast = Math.max(0, Math.min(100, value));
		save();
	}

	/**
	 * LED level for the brightest pixel. The slider moves along a gamma 2.2 curve,
	 * so each step looks like the same change to the eye.
	 */
	public static int peakFor(int brightness)
	{
		double t = clampBrightness(brightness) / 100.0;
		return Math.max(Shading.DEFAULT_FLOOR, (int) Math.round(255 * Math.pow(t, Shading.DEFAULT_GAMMA)));
	}

	private static int clampBrightness(int v)
	{
		return Math.max(1, Math.min(100, v));
	}

	/**
	 * While a slider is being dragged, changes take effect at once but are only
	 * written to disk when it is let go, not on every step of the drag.
	 */
	public synchronized void setSavingPaused(boolean paused)
	{
		savingPaused = paused;
		if (!paused && unsaved)
		{
			save();
		}
	}

	private void save()
	{
		if (savingPaused)
		{
			unsaved = true;
			return;
		}
		unsaved = false;
		if (file == null)
		{
			return;
		}
		Properties p = new Properties();
		for (Map.Entry<Side, Source> e : sources.entrySet())
		{
			p.setProperty(e.getKey().label() + ".source", e.getValue().name().toLowerCase());
			p.setProperty(e.getKey().label() + ".style", styles.get(e.getKey()).name().toLowerCase());
			p.setProperty(e.getKey().label() + ".icon", Boolean.toString(icons.get(e.getKey())));
			p.setProperty(e.getKey().label() + ".peak", Boolean.toString(peakLines.get(e.getKey())));
			Metric[] c = compact.get(e.getKey());
			p.setProperty(e.getKey().label() + ".compact", c[0].name().toLowerCase() + "," + c[1].name().toLowerCase());
			p.setProperty(e.getKey().label() + ".animation", animations.get(e.getKey()));
			p.setProperty(e.getKey().label() + ".clock", clockStyles.get(e.getKey()).name().toLowerCase());
			p.setProperty(e.getKey().label() + ".date", dateStyles.get(e.getKey()).name().toLowerCase());
			p.setProperty(e.getKey().label() + ".weather", weatherStyles.get(e.getKey()).name().toLowerCase());
		}
		p.setProperty("weather.unit", fahrenheit ? "fahrenheit" : "celsius");
		if (!MapTiles.DEFAULT_URL.equals(mapTiles))
		{
			p.setProperty("map.tiles", mapTiles);
		}
		p.setProperty("alarm.on", Boolean.toString(alarmOn));
		p.setProperty("alarm.time", String.format("%02d:%02d", alarmTime.getHour(), alarmTime.getMinute()));
		p.setProperty("alarm.repeat", alarmRepeat.name().toLowerCase());
		p.setProperty("alarm.ending", alarmEnding.name().toLowerCase());
		p.setProperty("alarm.sound", alarmSound.name().toLowerCase());
		p.setProperty("timer.sound", timerSound.name().toLowerCase());
		p.setProperty("sound.volume", Integer.toString(soundVolume));
		if (Double.isFinite(latitude) && Double.isFinite(longitude))
		{
			p.setProperty("sun.latitude", Double.toString(latitude));
			p.setProperty("sun.longitude", Double.toString(longitude));
			if (!placeName.isEmpty())
			{
				p.setProperty("sun.place", placeName);
			}
		}
		p.setProperty("brightness", Integer.toString(brightness));
		p.setProperty("contrast", Integer.toString(contrast));
		p.setProperty("runelite.port", Integer.toString(gamePort));
		p.setProperty("timer.ending", timerEnding.name().toLowerCase());
		p.setProperty("timer.style", timerStyle.name().toLowerCase());
		p.setProperty("timer.minutes", Integer.toString(timerMinutes));
		p.setProperty("timer.digits", Boolean.toString(timerDigits));
		p.setProperty("battery.saver", batterySaver.name().toLowerCase());
		p.setProperty("battery.level", Integer.toString(batteryLevel));
		p.setProperty("lock.action", lockAction.name().toLowerCase());
		p.setProperty("lock.animation", lockAnimation);
		p.setProperty("animation.speed", Integer.toString(animationSpeed));
		p.setProperty("light.follow", Boolean.toString(followLight));
		p.setProperty("auto.seconds", Integer.toString(autoSeconds));
		p.setProperty("runelite.xpdrops", Boolean.toString(xpDrops));
		p.setProperty("runelite.warn", Integer.toString(warnPercent));
		try
		{
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			p.store(out, "Frame Matrix Control settings");
			AtomicFiles.write(file, out.toByteArray());
		}
		catch (IOException e)
		{
			log.log(Level.WARNING, "Could not save " + file, e);
		}
	}
}
