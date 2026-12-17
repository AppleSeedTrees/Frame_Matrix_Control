package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import org.junit.Test;

public class CompositorTest
{
	/** A clock the test moves by hand. */
	static final class TestClock extends Clock
	{
		long millis = Instant.parse("2026-12-06T12:34:56Z").toEpochMilli();

		@Override
		public ZoneId getZone()
		{
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone)
		{
			return this;
		}

		@Override
		public Instant instant()
		{
			return Instant.ofEpochMilli(millis);
		}
	}

	private final TestClock clock = new TestClock();
	private final Settings settings = new Settings(null);
	private final DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
	private double cpu = 0.5;
	private double memory = 0.4;
	private final SystemStats stats = metric ->
	{
		switch (metric)
		{
			case CPU:
				return new Reading(cpu, (int) Math.round(cpu * 100), "cpu", true);
			case MEMORY:
				return new Reading(memory, (int) Math.round(memory * 100), "memory", true);
			case TEMPERATURE:
				return new Reading(0.5, 70, "70 °C", true);
			default:
				return Reading.unavailable("none");
		}
	};
	private final Compositor compositor = new Compositor(displays, settings, stats, clock);

	private static byte[] filled(int level)
	{
		byte[] img = new byte[Frame.PIXELS];
		java.util.Arrays.fill(img, (byte) level);
		return img;
	}

	private static boolean anyLit(byte[] img)
	{
		for (byte b : img)
		{
			if (b != 0)
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void appFrameShowsUntilItGoesStale()
	{
		compositor.submit(new Frame(filled(10), filled(20), 0, false));
		compositor.tick();
		assertTrue(compositor.snapshot().appSending);
		assertArrayEquals(filled(10), compositor.snapshot().left);
		assertArrayEquals(filled(20), compositor.snapshot().right);

		clock.millis += Compositor.APP_TIMEOUT_MS;
		compositor.tick();
		assertFalse(compositor.snapshot().appSending);
		assertFalse(anyLit(compositor.snapshot().left));
	}

	@Test
	public void appSwapFlagStillApplies()
	{
		compositor.submit(new Frame(filled(10), filled(20), 0, true));
		compositor.tick();
		assertArrayEquals(filled(20), compositor.snapshot().left);
	}

	@Test
	public void eachSideFollowsItsOwnSource()
	{
		settings.setSource(Side.LEFT, Source.CLOCK);
		settings.setSource(Side.RIGHT, Source.OFF);
		compositor.submit(new Frame(filled(10), filled(20), 0, false));
		compositor.tick();
		assertArrayEquals(ClockFace.render(LocalTime.of(12, 34, 56)), compositor.snapshot().left);
		assertFalse(anyLit(compositor.snapshot().right));
	}

	@Test
	public void cpuAndMemorySidesEaseTowardTheReadings()
	{
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setStyle(Side.LEFT, Style.FLAMES);
		settings.setSource(Side.RIGHT, Source.MEMORY);
		settings.setStyle(Side.RIGHT, Style.DASHBOARD);
		for (int i = 0; i < 60; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		assertTrue(anyLit(compositor.snapshot().left));
		assertArrayEquals(DashMeter.render(0.4, clock.millis / 1000.0), compositor.snapshot().right);
	}

	@Test
	public void everyMetricCanUseEitherStyle()
	{
		settings.setSource(Side.LEFT, Source.TEMPERATURE);
		settings.setStyle(Side.LEFT, Style.FLAMES);
		settings.setSource(Side.RIGHT, Source.TEMPERATURE);
		settings.setStyle(Side.RIGHT, Style.DASHBOARD);
		for (int i = 0; i < 60; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		double t = clock.millis / 1000.0;
		assertArrayEquals(FlameBar.render(0.5, t), compositor.snapshot().left);
		assertArrayEquals(DashMeter.render(0.5, 70, t), compositor.snapshot().right);
	}

	@Test
	public void compactAndRainDrawFromTheReadings()
	{
		settings.setSource(Side.LEFT, Source.COMPACT);
		settings.setCompact(Side.LEFT, 0, Metric.CPU);
		settings.setCompact(Side.LEFT, 1, Metric.TEMPERATURE);
		settings.setSource(Side.RIGHT, Source.MEMORY);
		settings.setStyle(Side.RIGHT, Style.RAIN);
		for (int i = 0; i < 60; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		double t = clock.millis / 1000.0;
		assertArrayEquals(CompactBars.render(0.5, 0.5, t), compositor.snapshot().left);
		assertArrayEquals(RainBar.render(0.4, t), compositor.snapshot().right);
	}

	@Test
	public void animatedBarStylePlaysItsAnimationInsideTheBar()
	{
		settings.setSource(Side.RIGHT, Source.MEMORY);
		settings.setStyle(Side.RIGHT, Style.HELIX);
		for (int i = 0; i < 60; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		assertArrayEquals(AnimatedBar.render(Animation.HELIX, 0.4, compositor.playSeconds(), Side.RIGHT, Frame.HEIGHT),
			compositor.snapshot().right);
	}

	@Test
	public void animatedBarsRunOnPlayTimeNotTheClock()
	{
		// A real clock reads billions of seconds, which broke the Clouds bar's noise into stripes.
		clock.millis = 1_766_000_000_000L;
		settings.setSource(Side.RIGHT, Source.MEMORY);
		settings.setStyle(Side.RIGHT, Style.CLOUDS);
		for (int i = 0; i < 30; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		assertTrue(compositor.playSeconds() < 10);
		assertArrayEquals(AnimatedBar.render(Animation.CLOUDS, 0.4, compositor.playSeconds(), Side.RIGHT, Frame.HEIGHT),
			compositor.snapshot().right);
	}

	@Test
	public void drawnBarStyleFollowsTheReading()
	{
		settings.setSource(Side.LEFT, Source.MEMORY);
		settings.setStyle(Side.LEFT, Style.FIZZ);
		for (int i = 0; i < 60; i++)
		{
			clock.millis += Compositor.TICK_MS;
			compositor.tick();
		}
		assertArrayEquals(ExtraBars.render(Style.FIZZ, 0.4, compositor.playSeconds(), Side.LEFT, Frame.HEIGHT),
			compositor.snapshot().left);
	}

	@Test
	public void missingSensorShowsDashes()
	{
		settings.setSource(Side.LEFT, Source.FAN);
		settings.setStyle(Side.LEFT, Style.DASHBOARD);
		compositor.tick();
		assertArrayEquals(DashMeter.render(0, -1, clock.millis / 1000.0), compositor.snapshot().left);
	}

	@Test
	public void identifyShowsLettersThenReturns()
	{
		settings.setSource(Side.LEFT, Source.OFF);
		compositor.identify();
		compositor.tick();
		assertArrayEquals(Glyphs.bigLetter('L'), compositor.snapshot().left);
		assertArrayEquals(Glyphs.bigLetter('R'), compositor.snapshot().right);
		clock.millis += Compositor.IDENTIFY_MS;
		compositor.tick();
		assertFalse(anyLit(compositor.snapshot().left));
	}

	@Test
	public void brightnessSliderUsesTheApprovedDefaults()
	{
		assertEquals(Shading.DEFAULT_PEAK, Settings.peakFor(Settings.DEFAULT_BRIGHTNESS));
		assertEquals(255, Settings.peakFor(100));
		assertTrue(Settings.peakFor(1) >= Shading.DEFAULT_FLOOR);
		for (int b = 2; b <= 100; b++)
		{
			assertTrue(Settings.peakFor(b) >= Settings.peakFor(b - 1));
		}
	}

	@Test
	public void settingsAreSavedAndReadBack() throws IOException
	{
		Path dir = Files.createTempDirectory("fmc");
		Path file = dir.resolve("settings.properties");
		Settings a = new Settings(file);
		a.setSource(Side.RIGHT, Source.CLOCK);
		a.setBrightness(70);
		Settings b = new Settings(file);
		assertEquals(Source.CLOCK, b.source(Side.RIGHT));
		assertEquals(Source.APPS, b.source(Side.LEFT));
		assertEquals(70, b.brightness());
	}

	@Test
	public void clockDrawsDigitsAndSecondsBar()
	{
		byte[] img = ClockFace.render(LocalTime.of(0, 0, 0));
		assertTrue(anyLit(img));
		byte[] later = ClockFace.render(LocalTime.of(0, 0, 59));
		assertFalse(java.util.Arrays.equals(img, later));
	}
}
