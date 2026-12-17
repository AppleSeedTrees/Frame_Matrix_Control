package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.Test;

/** The screen lock, room light, auto mode and the RuneLite XP drops and warnings. */
public class LockAutoGameTest
{
	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	private static long litSum(byte[] img)
	{
		long sum = 0;
		for (byte b : img)
		{
			sum += b & 0xFF;
		}
		return sum;
	}

	private static int max(byte[] img)
	{
		int m = 0;
		for (byte b : img)
		{
			m = Math.max(m, b & 0xFF);
		}
		return m;
	}

	// --- Screen lock ---

	@Test
	public void lockWatcherAsksLogindFirst()
	{
		List<List<String>> asked = new ArrayList<>();
		LockWatcher w = new LockWatcher(cmd ->
		{
			asked.add(cmd);
			return cmd.get(0).equals("loginctl") ? "yes\n" : null;
		}, "3");
		w.poll();
		assertTrue(w.locked());
		assertTrue(w.seen());
		assertEquals("3", asked.get(0).get(2));
		assertEquals(1, asked.size());
	}

	@Test
	public void lockWatcherFallsBackToTheScreenSaver()
	{
		LockWatcher w = new LockWatcher(cmd -> cmd.get(0).equals("dbus-send")
			? "method return time=1 sender=:1.2\n   boolean true\n" : null, null);
		w.poll();
		assertTrue(w.locked());
		assertTrue(w.how(), w.how().contains("screen saver"));
	}

	@Test
	public void lockWatcherTreatsNoAnswerAsUnlocked()
	{
		LockWatcher w = new LockWatcher(cmd -> null, "");
		w.poll();
		assertFalse(w.locked());
		assertFalse(w.seen());
	}

	@Test
	public void lockWatcherOnWindowsLooksForTheLockScreen()
	{
		List<List<String>> asked = new ArrayList<>();
		String[] answer = {"\"LogonUI.exe\",\"10412\",\"Console\",\"1\",\"41,236 K\"\r\n"};
		LockWatcher w = new LockWatcher(cmd ->
		{
			asked.add(cmd);
			return answer[0];
		}, null, true);
		w.poll();
		assertTrue(w.locked());
		assertTrue(w.seen());
		assertEquals("tasklist", asked.get(0).get(0));
		// Unlocked: tasklist finds no such program and says so.
		answer[0] = "INFO: No tasks are running which match the specified criteria.\r\n";
		w.poll();
		assertFalse(w.locked());
		assertTrue(w.seen());
		// No tasklist at all.
		answer[0] = null;
		w.poll();
		assertFalse(w.locked());
		assertFalse(w.seen());
	}

	@Test
	public void lockActionsParseAndSayIfTheyAnimate()
	{
		assertEquals(LockAction.ANIMATION, LockAction.parse("animation", LockAction.KEEP));
		assertEquals(LockAction.KEEP, LockAction.parse("nonsense", LockAction.KEEP));
		// Older settings named the animation itself, Fractal included.
		assertEquals(LockAction.ANIMATION, LockAction.parse("waves", LockAction.KEEP));
		assertEquals(LockAction.ANIMATION, LockAction.parse("fractal", LockAction.KEEP));
		assertFalse(LockAction.BLANK.animates());
		assertTrue(LockAction.ANIMATION.animates());
	}

	private static Compositor compositor(Settings settings, CompositorTest.TestClock clock,
		Function<Metric, Reading> stats)
	{
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		return new Compositor(displays, settings, stats::apply, clock);
	}

	@Test
	public void lockedScreenTurnsTheModulesOffOrAnimates()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> new Reading(0.8, 80, "busy", true));
		boolean[] locked = {false};
		c.setLocked(() -> locked[0]);
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setSource(Side.RIGHT, Source.CPU);
		settings.setLockAction(LockAction.BLANK);
		c.tick();
		assertTrue(litSum(c.snapshot().left) > 0);
		locked[0] = true;
		c.tick();
		assertEquals(0, litSum(c.snapshot().left));
		assertEquals(0, litSum(c.snapshot().right));
		settings.setLockAction(LockAction.ANIMATION);
		settings.setLockAnimation(Animation.WAVES);
		c.tick();
		assertTrue(litSum(c.snapshot().left) > 0);
		assertTrue(max(c.snapshot().left) <= Compositor.LOCK_MAX);
		settings.setLockAction(LockAction.KEEP);
		c.tick();
		assertTrue(max(c.snapshot().left) > Compositor.LOCK_MAX);
	}

	@Test
	public void timerStillShowsWhileLocked()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> Reading.unavailable("none"));
		c.setLocked(() -> true);
		settings.setLockAction(LockAction.BLANK);
		c.countdown().start(60);
		c.tick();
		assertTrue(litSum(c.snapshot().left) + litSum(c.snapshot().right) > 0);
	}

	// --- Room light ---

	@Test
	public void roomLightTargets()
	{
		assertEquals(1.0, AmbientLight.target(-1), 1e-9);
		assertEquals(AmbientLight.DARK_FACTOR, AmbientLight.target(0), 1e-9);
		assertEquals(1.0, AmbientLight.target(5000), 1e-9);
		double mid = AmbientLight.target(60);
		assertTrue(mid > AmbientLight.DARK_FACTOR && mid < 1);
		assertTrue(AmbientLight.target(100) > AmbientLight.target(20));
	}

	@Test
	public void roomLightEasesAndOffMeansFull()
	{
		AmbientLight a = new AmbientLight();
		double first = a.step(0, true);
		assertTrue(first < 1 && first > AmbientLight.DARK_FACTOR);
		double f = first;
		for (int i = 0; i < 200; i++)
		{
			f = a.step(0, true);
		}
		assertEquals(AmbientLight.DARK_FACTOR, f, 0.01);
		for (int i = 0; i < 200; i++)
		{
			f = a.step(0, false);
		}
		assertEquals(1.0, f, 0.01);
	}

	@Test
	public void darkRoomLowersThePeak()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> new Reading(0.5, 50, "half", true));
		c.setLux(() -> 0);
		settings.setSource(Side.LEFT, Source.CPU);
		c.tick();
		int full = c.snapshot().peak;
		settings.setFollowLight(true);
		for (int i = 0; i < 200; i++)
		{
			clock.millis += 100;
			c.tick();
		}
		assertTrue(c.snapshot().peak < full);
		assertTrue(c.snapshot().peak >= Shading.DEFAULT_FLOOR);
	}

	@Test
	public void lightSensorReadsInputOrRawTimesScale() throws IOException
	{
		Path sys = Files.createTempDirectory("sys");
		Path proc = Files.createTempDirectory("proc");
		LinuxStats s = new LinuxStats(sys, proc, f -> Files.readString(f, StandardCharsets.US_ASCII),
			() -> 1_000_000, () -> new long[] {1, 0});
		s.poll();
		assertEquals(-1, s.lux(), 1e-9);
		// Linux calls it iio:device0, but Windows can't make a folder with a colon.
		Path dev = sys.resolve("bus/iio/devices/device0");
		Files.createDirectories(dev);
		Files.writeString(dev.resolve("in_illuminance_raw"), "200\n");
		Files.writeString(dev.resolve("in_illuminance_scale"), "0.5\n");
		s.poll();
		assertEquals(100, s.lux(), 1e-9);
		Files.writeString(dev.resolve("in_illuminance_input"), "42.5\n");
		s.poll();
		assertEquals(42.5, s.lux(), 1e-9);
	}

	// --- Auto mode ---

	@Test
	public void rotationStepsThroughWhatIsAvailable()
	{
		Function<Metric, Reading> read = m -> m == Metric.CPU || m == Metric.MEMORY || m == Metric.TEMPERATURE
			? new Reading(0.3, 30, "", true) : Reading.unavailable("none");
		Metric first = AutoMode.rotate(0, Side.LEFT, 10, read);
		Metric second = AutoMode.rotate(10_000, Side.LEFT, 10, read);
		Metric again = AutoMode.rotate(9_999, Side.LEFT, 10, read);
		assertEquals(first, again);
		assertTrue(first != second);
		assertTrue(AutoMode.rotate(0, Side.RIGHT, 10, read) != first);
		assertEquals(AutoMode.CALM, AutoMode.rotate(0, Side.LEFT, 10, m -> Reading.unavailable("none")));
	}

	@Test
	public void severityFlagsOnlyWhatIsUnusual()
	{
		assertEquals(0, AutoMode.severity(Metric.CPU, new Reading(0.4, 40, "", true), -1), 1e-9);
		assertTrue(AutoMode.severity(Metric.CPU, new Reading(0.95, 95, "", true), -1) >= 1);
		assertTrue(AutoMode.severity(Metric.TEMPERATURE, new Reading(0.9, 92, "", true), -1) >= 1);
		assertEquals(0, AutoMode.severity(Metric.TEMPERATURE, new Reading(0.7, 70, "", true), -1), 1e-9);
		assertTrue(AutoMode.severity(Metric.BATTERY, null, 10) >= 1);
		assertEquals(0, AutoMode.severity(Metric.BATTERY, null, 60), 1e-9);
		assertEquals(0, AutoMode.severity(Metric.BATTERY, null, -1), 1e-9);
		assertEquals(0, AutoMode.severity(Metric.GPU_DISCRETE, Reading.asleep("asleep"), -1), 1e-9);
	}

	@Test
	public void unusualHoldsThenGoesBackToCalm()
	{
		Map<Metric, Reading> now = new EnumMap<>(Metric.class);
		Function<Metric, Reading> read = m -> now.getOrDefault(m, new Reading(0.2, 40, "", true));
		AutoMode auto = new AutoMode();
		assertEquals(Metric.CPU, auto.unusual(0, read, () -> -1));
		now.put(Metric.MEMORY, new Reading(0.95, 95, "", true));
		assertEquals(Metric.MEMORY, auto.unusual(1_000, read, () -> -1));
		now.remove(Metric.MEMORY);
		assertEquals(Metric.MEMORY, auto.unusual(5_000, read, () -> -1));
		assertEquals(Metric.CPU, auto.unusual(1_000 + AutoMode.HOLD_MS + 1, read, () -> -1));
		assertEquals(Metric.BATTERY, auto.unusual(30_000, read, () -> 5));
	}

	@Test
	public void autoSideDrawsAndTellsTheWindowWhatItShows()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> m == Metric.CPU || m == Metric.MEMORY
			? new Reading(0.5, 50, "half", true) : Reading.unavailable("none"));
		settings.setSource(Side.LEFT, Source.AUTO_ROTATE);
		settings.setSource(Side.RIGHT, Source.AUTO_UNUSUAL);
		c.tick();
		assertNotNull(c.autoShowing(Side.LEFT));
		assertEquals(Metric.CPU, c.autoShowing(Side.RIGHT));
		assertTrue(litSum(c.snapshot().left) > 0);
		assertTrue(litSum(c.snapshot().right) > 0);
		settings.setSource(Side.LEFT, Source.CPU);
		assertNull(c.autoShowing(Side.LEFT));
	}

	// --- RuneLite extras ---

	@Test
	public void xpTrackerSpotsGainsAndForgetsOnLogout()
	{
		GameAlerts.XpTracker t = new GameAlerts.XpTracker();
		Map<String, Long> xp = new HashMap<>();
		xp.put("Attack", 1000L);
		xp.put("Hitpoints", 500L);
		assertNull(t.update(xp, 0));
		xp.put("Attack", 1040L);
		xp.put("Hitpoints", 513L);
		GameAlerts.XpDrop d = t.update(xp, 600);
		assertEquals(53, d.amount);
		assertEquals("Attack", d.skill);
		assertEquals(600, d.at);
		assertNull(t.update(xp, 1200));
		assertNull(t.update(new HashMap<>(), 1800));
		xp.put("Attack", 2000L);
		assertNull(t.update(xp, 2400));
	}

	@Test
	public void xpDropFlashesRisesAndFades()
	{
		byte[] base = new byte[Frame.PIXELS];
		Arrays.fill(base, (byte) 200);
		byte[] start = GameAlerts.xpDrop(base, 53, 0);
		assertEquals(255, at(start, 0, 0));
		assertEquals(Math.round(200 * GameAlerts.DIM_BEHIND), at(start, 4, 1));
		byte[] mid = GameAlerts.xpDrop(null, 53, GameAlerts.DROP_MS / 3);
		assertEquals(0, at(mid, 0, 0));
		assertEquals(255, max(mid));
		byte[] end = GameAlerts.xpDrop(null, 53, GameAlerts.DROP_MS);
		assertEquals(0, litSum(end));
	}

	@Test
	public void lowHpPulsesTheWholeEdgeAndPrayerOnlyTopAndBottom()
	{
		byte[] hp = new byte[Frame.PIXELS];
		GameAlerts.pulse(hp, 0.2, true, false);
		assertTrue(at(hp, 0, 17) > 0);
		assertTrue(at(hp, 4, 0) > 0);
		assertEquals(0, at(hp, 4, 17));
		byte[] prayer = new byte[Frame.PIXELS];
		GameAlerts.pulse(prayer, 0.4, false, true);
		assertEquals(0, at(prayer, 0, 17));
		assertTrue(at(prayer, 4, 0) > 0 && at(prayer, 4, 0) <= GameAlerts.PRAYER_LEVEL);
	}

	@Test
	public void xpDropShowsOnTheRightWhenNeitherSideShowsTheGame()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> Reading.unavailable("none"));
		c.setXpDrops(() -> new GameAlerts.XpDrop(25, "Attack", clock.millis));
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setSource(Side.RIGHT, Source.MEMORY);
		c.tick();
		assertEquals(255, at(c.snapshot().right, 0, 0));
		assertTrue(at(c.snapshot().left, 0, 0) < 255);
		settings.setXpDrops(false);
		c.tick();
		assertTrue(at(c.snapshot().right, 0, 0) < 255);
	}

	@Test
	public void lowHitpointsPulsesBothSides()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = compositor(settings, clock, m -> m == Metric.HITPOINTS
			? new Reading(0.1, 9, "9 / 90", true) : Reading.unavailable("none"));
		clock.millis += 200;
		c.tick();
		assertTrue(at(c.snapshot().left, 0, 17) > 0);
		assertTrue(at(c.snapshot().right, 0, 17) > 0);
		settings.setWarnPercent(0);
		c.tick();
		assertEquals(0, at(c.snapshot().right, 0, 17));
	}

	@Test
	public void newSettingsSurviveARestart() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		s.setLockAction(LockAction.ANIMATION);
		s.setFollowLight(true);
		s.setAutoSeconds(500);
		s.setXpDrops(false);
		s.setWarnPercent(40);
		Settings back = new Settings(file);
		assertEquals(LockAction.ANIMATION, back.lockAction());
		assertTrue(back.followLight());
		assertEquals(120, back.autoSeconds());
		assertFalse(back.xpDrops());
		assertEquals(40, back.warnPercent());
	}
}
