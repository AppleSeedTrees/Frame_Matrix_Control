package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.Test;

/** The ocean countdown timer: its state, its pictures, the window's settings, the API and --timer. */
public class TimerTest
{
	private final CompositorTest.TestClock clock = new CompositorTest.TestClock();
	private final CountdownTimer timer = new CountdownTimer(clock);

	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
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

	private static int lit(byte[] img)
	{
		int n = 0;
		for (byte b : img)
		{
			if (b != 0)
			{
				n++;
			}
		}
		return n;
	}

	@Test
	public void runsPausesAndReachesZero()
	{
		assertEquals(CountdownTimer.State.IDLE, timer.state());
		timer.start(60);
		assertEquals(CountdownTimer.State.RUNNING, timer.state());
		clock.millis += 15_000;
		assertEquals(45_000, timer.remainingMs());
		assertEquals(0.75, timer.fractionLeft(), 1e-9);
		assertEquals("00:45 left", timer.describe());

		timer.togglePause();
		clock.millis += 100_000;
		assertEquals(CountdownTimer.State.PAUSED, timer.state());
		assertEquals(45_000, timer.remainingMs());
		timer.togglePause();
		clock.millis += 45_000;
		assertEquals(CountdownTimer.State.ENDING, timer.state());
		assertEquals(0, timer.msSinceFinished());
		assertEquals("Time's up", timer.describe());
	}

	@Test
	public void endingThenDoneThenFadesBackByItself()
	{
		timer.start(1);
		clock.millis += 1000 + CountdownTimer.ENDING_MS;
		assertEquals(CountdownTimer.State.DONE, timer.state());
		clock.millis += CountdownTimer.DONE_MS;
		assertEquals(CountdownTimer.State.FADING, timer.state());
		assertEquals(CountdownTimer.State.DONE, timer.fadingFrom());
		clock.millis += CountdownTimer.FADE_MS;
		assertEquals(CountdownTimer.State.IDLE, timer.state());
	}

	@Test
	public void cancelFadesFromWhereItWas()
	{
		timer.start(100);
		clock.millis += 50_000;
		timer.cancel();
		assertEquals(CountdownTimer.State.FADING, timer.state());
		assertEquals(CountdownTimer.State.RUNNING, timer.fadingFrom());
		assertEquals(0.5, timer.fractionLeft(), 1e-9);
		clock.millis += CountdownTimer.FADE_MS / 2;
		assertEquals(0.5, timer.fadeProgress(), 1e-9);
		clock.millis += CountdownTimer.FADE_MS;
		assertEquals(CountdownTimer.State.IDLE, timer.state());
		timer.cancel();
		assertEquals(CountdownTimer.State.IDLE, timer.state());
	}

	@Test
	public void rejectsLengthsTheDisplayCannotShow()
	{
		for (long bad : new long[]{0, -5, CountdownTimer.MAX_SECONDS + 1})
		{
			try
			{
				timer.start(bad);
				fail("accepted " + bad);
			}
			catch (IllegalArgumentException expected)
			{
				// good
			}
		}
		timer.start(CountdownTimer.MAX_SECONDS);
		assertEquals("99:59", CountdownTimer.clockText(timer.remainingMs()));
		assertEquals("00:01", CountdownTimer.clockText(1));
	}

	@Test
	public void waterDrainsFromTheTopSmoothly()
	{
		byte[] full = TimerFace.water(1, 0, true);
		assertTrue(at(full, 4, 0) > 0);
		assertTrue(at(full, 4, Frame.HEIGHT - 1) > 0);
		assertEquals(0, lit(TimerFace.water(0, 0, false)));

		// Half full and still: the top half is dry, the bottom half wet.
		byte[] half = TimerFace.water(0.5, 0, true);
		assertEquals(0, at(half, 4, 16));
		assertEquals(TimerFace.STILL_SURFACE, at(half, 4, 17));
		// A quarter of a row more water lights the row above a quarter as brightly.
		byte[] more = TimerFace.water(0.5 + 0.25 / Frame.HEIGHT, 0, true);
		int quarter = at(more, 4, 16);
		assertTrue("got " + quarter, Math.abs(quarter - TimerFace.STILL_SURFACE * 0.25) <= 1);
	}

	@Test
	public void pausedWaterIsStillAndDimmer()
	{
		byte[] still1 = TimerFace.water(0.6, 1.0, true);
		byte[] still2 = TimerFace.water(0.6, 2.3, true);
		assertArrayEquals(still1, still2);
		assertFalse(java.util.Arrays.equals(TimerFace.water(0.6, 1.0, false), TimerFace.water(0.6, 2.3, false)));
		assertTrue(max(still1) < max(TimerFace.water(0.6, 1.0, false)));
	}

	@Test
	public void digitsShowMinutesOverSeconds()
	{
		byte[] img = TimerFace.digits(17 * 60_000 + 30_000, false);
		byte[] want = new byte[Frame.PIXELS];
		Digits.drawPair(want, 17, 4, 2, TimerFace.MINUTES_LEVEL);
		Digits.drawPair(want, 30, 20, 2, TimerFace.SECONDS_LEVEL);
		assertArrayEquals(want, img);
		assertTrue(max(TimerFace.digits(17 * 60_000, true)) < TimerFace.MINUTES_LEVEL);
	}

	@Test
	public void endingsAreCalmAndEndDark()
	{
		for (TimerEnding e : TimerEnding.values())
		{
			int lit = 0;
			for (long ms = 0; ms < CountdownTimer.ENDING_MS; ms += 100)
			{
				for (Side side : Side.values())
				{
					byte[] img = TimerFace.ending(e, ms, side);
					assertTrue(e + " too bright at " + ms, max(img) <= TimerFace.MAX_LEVEL);
					lit += lit(img);
				}
			}
			assertTrue(e + " shows nothing", lit > 0);
			// By the end the modules are nearly dark, ready for the breathing "00".
			for (Side side : Side.values())
			{
				assertTrue(e + " still bright at the end",
					max(TimerFace.ending(e, CountdownTimer.ENDING_MS - 100, side)) < 60);
			}
		}
	}

	@Test
	public void ripplesSpreadAndSoften()
	{
		// Rings reach the right module later than the left.
		assertTrue(lit(TimerFace.ripples(1.2, Side.LEFT)) > 0);
		assertEquals(0, lit(TimerFace.ripples(1.0, Side.RIGHT)));
		assertTrue(lit(TimerFace.ripples(2.4, Side.RIGHT)) > 0);
		// Each drop is softer than the one before.
		assertTrue(max(TimerFace.ripples(6.9, Side.LEFT)) < max(TimerFace.ripples(0.9, Side.LEFT)));
		assertTrue(TimerFace.tideHeight(5) > TimerFace.tideHeight(13));
		assertEquals(0, TimerFace.tideHeight(18), 1e-9);
	}

	@Test
	public void doneBreathesDimly()
	{
		int low = max(TimerFace.done(0, true));
		int high = max(TimerFace.done(2000, true));
		assertTrue(high > low);
		assertTrue(high <= 80);
		assertTrue(lit(TimerFace.done(2000, false)) == Frame.WIDTH);
	}

	@Test
	public void compositorShowsTheTimerThenFadesBack()
	{
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.CLOCK);
		settings.setSource(Side.RIGHT, Source.OFF);
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> Reading.unavailable("x"), clock);
		CountdownTimer t = c.countdown();
		t.start(600);
		clock.millis += 150_000;
		c.tick();
		assertArrayEquals(TimerFace.digits(450_000, false), c.snapshot().right);
		assertEquals(0, at(c.snapshot().left, 4, 7));
		assertTrue(at(c.snapshot().left, 4, 12) > 0);

		settings.setTimerDigits(false);
		c.tick();
		assertTrue(at(c.snapshot().right, 4, 12) > 0);

		t.cancel();
		clock.millis += CountdownTimer.FADE_MS + 1;
		c.tick();
		assertArrayEquals(ClockFace.render(java.time.LocalTime.now(clock)), c.snapshot().left);
		assertEquals(0, lit(c.snapshot().right));
	}

	@Test
	public void timerSettingsAreRemembered() throws IOException
	{
		Path file = Files.createTempDirectory("fmc").resolve("settings.properties");
		Settings a = new Settings(file);
		assertEquals(TimerEnding.RIPPLES, a.timerEnding());
		assertEquals(Settings.DEFAULT_TIMER_MINUTES, a.timerMinutes());
		a.setTimerEnding(TimerEnding.SWELL);
		a.setTimerMinutes(500);
		a.setTimerDigits(false);
		Settings b = new Settings(file);
		assertEquals(TimerEnding.SWELL, b.timerEnding());
		assertEquals(99, b.timerMinutes());
		assertFalse(b.timerDigits());
	}

	@Test
	public void parsesTimerLengths()
	{
		assertEquals(1500, TimerCommand.parseSeconds("25m"));
		assertEquals(1500, TimerCommand.parseSeconds("25"));
		assertEquals(90, TimerCommand.parseSeconds("90s"));
		assertEquals(90, TimerCommand.parseSeconds("1m30s"));
		assertEquals(90, TimerCommand.parseSeconds(" 1M 30S "));
		assertEquals(3600, TimerCommand.parseSeconds("1h"));
		for (String bad : new String[]{"", "0", "abc", "5x", "1m30", "2h", "m", "-5m"})
		{
			try
			{
				TimerCommand.parseSeconds(bad);
				fail("accepted " + bad);
			}
			catch (IllegalArgumentException expected)
			{
				// good
			}
		}
	}

	@Test
	public void localApiStartsPausesAndStopsTheTimer() throws IOException
	{
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		FrameSink sink = new FrameSink()
		{
			@Override
			public void submit(Frame frame)
			{
			}

			@Override
			public void clear()
			{
			}
		};
		try (FrameServer server = new FrameServer(0, displays, sink, null, timer))
		{
			server.start();
			int port = server.port();
			assertEquals(204, TimerCommand.post(port, "/timer", "1500"));
			assertEquals(CountdownTimer.State.RUNNING, timer.state());
			assertEquals(1_500_000, timer.remainingMs());
			assertEquals(204, TimerCommand.post(port, "/timer/pause", ""));
			assertEquals(CountdownTimer.State.PAUSED, timer.state());
			assertEquals(400, TimerCommand.post(port, "/timer", "nope"));
			assertEquals(400, TimerCommand.post(port, "/timer", "999999"));
			assertEquals(404, TimerCommand.post(port, "/timer/other", ""));
			assertEquals(204, TimerCommand.post(port, "/timer/cancel", ""));
			assertEquals(CountdownTimer.State.FADING, timer.state());
			assertEquals(0, TimerCommand.run("stop", port));
			assertEquals(2, TimerCommand.run("soon", port));
		}
	}
}
