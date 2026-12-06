package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.Test;

public class RainAndCompactTest
{
	/** Highest row of the water: the first row, from the bottom up, where every column is lit. */
	private static int waterTop(byte[] img)
	{
		int top = Frame.HEIGHT;
		for (int y = Frame.HEIGHT - 1; y >= 0; y--)
		{
			boolean full = true;
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				full &= img[Frame.index(x, y)] != 0;
			}
			if (!full)
			{
				break;
			}
			top = y;
		}
		return top;
	}

	@Test
	public void rainTankRisesWithTheReading()
	{
		int previous = Frame.HEIGHT + 1;
		for (double fill = 0; fill <= 1.0; fill += 0.25)
		{
			int top = waterTop(RainBar.render(fill, 0.0));
			assertTrue("fill " + fill, top < previous);
			previous = top;
		}
		assertTrue(waterTop(RainBar.render(1.0, 0.0)) >= RainBar.HEADROOM - 2);
	}

	@Test
	public void moreRainAsTheBarGrows()
	{
		assertEquals(1, RainBar.dropCount(0));
		assertEquals(RainBar.MAX_DROPS, RainBar.dropCount(1));
		for (int i = 1; i <= 10; i++)
		{
			assertTrue(RainBar.dropCount(i / 10.0) >= RainBar.dropCount((i - 1) / 10.0));
		}
		// Count lit sky pixels over a few seconds: a full tank rains more than a low one.
		assertTrue(skyPixels(0.9) > skyPixels(0.1));
	}

	@Test
	public void dropsFallOneRowPerUpdateWithADimTrail()
	{
		// Follow the drop whose head is in the sky: one tick later it is one row lower.
		double tick = Compositor.TICK_MS / 1000.0;
		int checked = 0;
		for (int f = 0; f < 40; f++)
		{
			byte[] now = RainBar.render(0.0, f * tick);
			byte[] next = RainBar.render(0.0, (f + 1) * tick);
			int top = waterTop(now) - 2;
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				for (int y = 1; y < top - 1; y++)
				{
					if ((now[Frame.index(x, y)] & 0xFF) == RainBar.HEAD)
					{
						assertEquals(RainBar.TRAIL, now[Frame.index(x, y - 1)] & 0xFF);
						assertEquals(RainBar.HEAD, next[Frame.index(x, y + 1)] & 0xFF);
						checked++;
					}
				}
			}
		}
		assertTrue(checked > 10);
	}

	private static int skyPixels(double fill)
	{
		int n = 0;
		for (int f = 0; f < 40; f++)
		{
			byte[] img = RainBar.render(fill, f / 10.0);
			int top = waterTop(img) - 2;
			for (int y = 0; y < top; y++)
			{
				for (int x = 0; x < Frame.WIDTH; x++)
				{
					n += img[Frame.index(x, y)] != 0 ? 1 : 0;
				}
			}
		}
		return n;
	}

	@Test
	public void rainRipplesAndRepeats()
	{
		assertFalse(Arrays.equals(RainBar.render(0.5, 1.0), RainBar.render(0.5, 1.3)));
		assertArrayEquals(RainBar.render(0.5, 2.2), RainBar.render(0.5, 2.2));
	}

	@Test
	public void compactDrawsTwoSeparateBars()
	{
		byte[] img = CompactBars.render(0.9, 0.1, 1.0);
		for (int y = 0; y < Frame.HEIGHT; y++)
		{
			assertEquals("gap column, row " + y, 0, img[Frame.index(4, y)]);
		}
		// The busier left bar reaches much higher than the right one.
		int leftLit = 0;
		int rightLit = 0;
		for (int y = 0; y < Frame.HEIGHT; y++)
		{
			leftLit += img[Frame.index(1, y)] != 0 ? 1 : 0;
			rightLit += img[Frame.index(7, y)] != 0 ? 1 : 0;
		}
		assertTrue(leftLit > rightLit + 10);
	}

	@Test
	public void compactChoicesAreSaved() throws IOException
	{
		Path file = Files.createTempDirectory("fmc").resolve("settings.properties");
		Settings a = new Settings(file);
		assertEquals(Metric.CPU, a.compact(Side.LEFT, 0));
		a.setCompact(Side.RIGHT, 1, Metric.NETWORK);
		a.setStyle(Side.LEFT, Style.RAIN);
		Settings b = new Settings(file);
		assertEquals(Metric.NETWORK, b.compact(Side.RIGHT, 1));
		assertEquals(Metric.TEMPERATURE, b.compact(Side.RIGHT, 0));
		assertEquals(Style.RAIN, b.style(Side.LEFT));
	}

	@Test
	public void briefReadingsForTheWindow()
	{
		assertEquals("Temp 54 °C", Metric.TEMPERATURE.brief(new Reading(0.1, 54, "", true)));
		assertEquals("Fan 1800 RPM", Metric.FAN.brief(new Reading(0.4, 18, "", true)));
		assertEquals("CPU 3 %", Metric.CPU.brief(new Reading(0.03, 3, "", true)));
		assertEquals("Fan --", Metric.FAN.brief(Reading.unavailable("x")));
	}
}
