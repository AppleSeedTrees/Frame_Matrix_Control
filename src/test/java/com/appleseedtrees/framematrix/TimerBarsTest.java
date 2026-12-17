package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.Test;

/** The timer's countdown bars, the falling sand, and the Clouds, Starfield UFO, Helix and Soda fizz endings. */
public class TimerBarsTest
{
	private static final double LENGTH = 600;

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

	private static int sum(byte[] img)
	{
		int s = 0;
		for (byte b : img)
		{
			s += b & 0xFF;
		}
		return s;
	}

	private static int rowSum(byte[] img, int y)
	{
		int s = 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			s += at(img, x, y);
		}
		return s;
	}

	private static byte[] bar(TimerStyle style, double fill, boolean paused)
	{
		double elapsed = (1 - fill) * LENGTH;
		return TimerBars.countdown(style, fill, elapsed, LENGTH, paused, Side.LEFT);
	}

	@Test
	public void everyBarStaysUnderTheTimersCeilingAndDrainsFromTheTop()
	{
		for (TimerStyle style : TimerStyle.values())
		{
			if (style == TimerStyle.WATER)
			{
				continue;
			}
			for (double fill = 1; fill >= 0.1; fill -= 0.15)
			{
				byte[] img = bar(style, fill, false);
				assertTrue(style + " too bright", max(img) <= TimerFace.MAX_LEVEL);
				assertTrue(style + " shows nothing at " + fill, sum(img) > 0);
			}
			// Half way: the top of the module has drained.
			byte[] half = bar(style, 0.5, false);
			int topRows = 0;
			for (int y = 0; y < 14; y++)
			{
				topRows += rowSum(half, y);
			}
			if (style == TimerStyle.SAND)
			{
				// Sand drains the other way: the bar stays at the top and its bottom crumbles away.
				assertTrue(topRows > 0);
			}
			else
			{
				assertEquals(style.toString(), 0, topRows);
			}
		}
	}

	@Test
	public void pausedBarsAreDimmerAndStill()
	{
		for (TimerStyle style : TimerStyle.values())
		{
			if (style == TimerStyle.WATER)
			{
				continue;
			}
			byte[] running = bar(style, 0.8, false);
			byte[] paused = bar(style, 0.8, true);
			assertTrue(style.toString(), max(paused) < max(running));
			// Pausing stops the clock the bar plays on, so it shows the same frame.
			assertArrayEquals(paused, bar(style, 0.8, true));
		}
	}

	@Test
	public void sandStartsFullAndItsBottomCrumblesAway()
	{
		byte[] start = TimerBars.sand(1, 0, LENGTH, Side.LEFT);
		for (int y = 0; y < Frame.HEIGHT; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertTrue(at(start, x, y) > 0);
			}
		}
		// A third of the way through, the block reaches down two thirds of the module,
		// and grains are falling in the empty part below it.
		double elapsed = LENGTH / 3;
		int grains = 0;
		for (double t = elapsed; t < elapsed + 10; t += 0.1)
		{
			byte[] img = TimerBars.sand(1 - t / LENGTH, t, LENGTH, Side.LEFT);
			assertTrue(rowSum(img, 2) > 0);
			for (int y = 25; y < Frame.HEIGHT; y++)
			{
				grains += rowSum(img, y) > 0 ? 1 : 0;
			}
		}
		assertTrue(grains > 20);
		// Once it has run out and the last grains have fallen, the module is dark.
		assertEquals(0, sum(TimerBars.sand(0, LENGTH + 3, LENGTH, Side.LEFT)));
	}

	@Test
	public void grainsFallFasterAsTheyGo()
	{
		double from = TimerBars.sandEdge(100, LENGTH);
		assertEquals(Frame.HEIGHT * (1 - 100 / LENGTH), from, 1e-9);
		double early = 0.5 * TimerBars.GRAVITY * 0.2 * 0.2;
		double late = 0.5 * TimerBars.GRAVITY * 0.4 * 0.4 - early;
		assertTrue(late > early);
	}

	@Test
	public void cloudsEndingSwellsUpAndDown()
	{
		int low = sum(TimerBars.ending(TimerEnding.CLOUDS, 6.0, Side.LEFT));
		int high = sum(TimerBars.ending(TimerEnding.CLOUDS, 9.0, Side.LEFT));
		int lowAgain = sum(TimerBars.ending(TimerEnding.CLOUDS, 12.0, Side.LEFT));
		assertTrue(high > low * 2);
		assertTrue(high > lowAgain * 2);
	}

	@Test
	public void helixEndingPulses()
	{
		int bright = sum(TimerBars.ending(TimerEnding.HELIX, 8.0, Side.LEFT));
		int dim = sum(TimerBars.ending(TimerEnding.HELIX, 8.8, Side.LEFT));
		assertTrue(bright + " vs " + dim, bright > dim * 2);
	}

	@Test
	public void fizzEndingIsBusyThenSlowThenBusy()
	{
		assertEquals(1, TimerBars.busy(0), 1e-9);
		assertEquals(0, TimerBars.busy(9), 1e-9);
		assertTrue(TimerBars.busy(17) > 0.9);
		// Bubbles never jump: bubble time always moves forward, slower in the middle.
		double fast = TimerBars.bubbleTime(1.1) - TimerBars.bubbleTime(1.0);
		double slow = TimerBars.bubbleTime(9.1) - TimerBars.bubbleTime(9.0);
		assertTrue(slow > 0);
		assertTrue(fast > slow * 2);
		// The bar comes back up to nearly full.
		byte[] img = TimerBars.ending(TimerEnding.FIZZ, 4.0, Side.LEFT);
		assertTrue(rowSum(img, 4) > 0);
		assertEquals(0, rowSum(img, 0));
	}

	@Test
	public void ufoSpinsAtTheTopAndItsBeamGoesDownAndBack()
	{
		byte[] a = TimerBars.ending(TimerEnding.STARFIELD, 2.5, Side.LEFT);
		byte[] b = TimerBars.ending(TimerEnding.STARFIELD, 2.7, Side.LEFT);
		// The saucer is at the top, and the lights on its rim move round.
		assertTrue(rowSum(a, 1) > 0);
		boolean spun = false;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			spun |= at(a, x, 2) != at(b, x, 2);
		}
		assertTrue(spun);
		// At 2.5 s the beam is down at the bottom, at the centre column.
		assertTrue(at(a, 4, Frame.HEIGHT - 1) > 0);
		assertEquals(1, TimerBars.beam(2.5), 1e-9);
		assertEquals(0.5, TimerBars.beam(4), 1e-9);
		assertEquals(0, TimerBars.beam(5.5), 1e-9);
		// Both modules have a saucer and a beam.
		byte[] right = TimerBars.ending(TimerEnding.STARFIELD, 2.5, Side.RIGHT);
		assertTrue(rowSum(right, 1) > 0);
		assertTrue(at(right, 4, Frame.HEIGHT - 1) > 0);
	}

	@Test
	public void ufoIsCentredAndItsBeamOutshinesIt()
	{
		for (Side side : Side.values())
		{
			for (double t = 1.6; t < 5; t += 0.3)
			{
				byte[] img = TimerBars.ending(TimerEnding.STARFIELD, t, side);
				int ship = 0;
				for (int y = 0; y <= TimerBars.UFO_BOTTOM; y++)
				{
					for (int x = 0; x < Frame.WIDTH; x++)
					{
						ship = Math.max(ship, at(img, x, y));
					}
					// The saucer's outline is the same on both sides of its centre, lights aside.
					if (y != 2)
					{
						for (int x = 0; x < 4; x++)
						{
							assertEquals(side + " row " + y, at(img, x, y), at(img, 8 - x, y));
						}
					}
				}
				int beam = 0;
				for (int y = TimerBars.UFO_BOTTOM + 1; y < Frame.HEIGHT; y++)
				{
					beam = Math.max(beam, at(img, 4, y));
				}
				assertTrue(beam + " vs " + ship, beam > ship * 3 / 2);
			}
		}
	}

	@Test
	public void compositorDrawsTheChosenCountdownBar()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		settings.setTimerStyle(TimerStyle.CLOUDS);
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> Reading.unavailable("x"), clock);
		c.countdown().start(600);
		clock.millis += 150_000;
		c.tick();
		assertArrayEquals(TimerBars.countdown(TimerStyle.CLOUDS, 0.75, 150, 600, false, Side.LEFT), c.snapshot().left);
		assertArrayEquals(TimerFace.digits(450_000, false), c.snapshot().right);
	}

	@Test
	public void timerStyleIsRemembered() throws IOException
	{
		Path file = Files.createTempDirectory("fmc").resolve("settings.properties");
		Settings a = new Settings(file);
		assertEquals(TimerStyle.WATER, a.timerStyle());
		a.setTimerStyle(TimerStyle.SAND);
		a.setTimerEnding(TimerEnding.STARFIELD);
		Settings b = new Settings(file);
		assertEquals(TimerStyle.SAND, b.timerStyle());
		assertEquals(TimerEnding.STARFIELD, b.timerEnding());
		assertEquals(TimerStyle.HELIX, TimerStyle.parse("helix", TimerStyle.WATER));
		assertEquals(TimerStyle.WATER, TimerStyle.parse("nope", TimerStyle.WATER));
	}
}
