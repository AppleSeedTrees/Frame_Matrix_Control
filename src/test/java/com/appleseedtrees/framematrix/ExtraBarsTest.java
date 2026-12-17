package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** Soda fizz, Lightning, Equalizer, Starfield and Vine bars. */
public class ExtraBarsTest
{
	private static final Style[] DRAWN = {Style.FIZZ, Style.LIGHTNING, Style.EQUALIZER, Style.STARFIELD, Style.VINE};

	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	private static boolean rowDark(byte[] img, int y)
	{
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			if (at(img, x, y) != 0)
			{
				return false;
			}
		}
		return true;
	}

	private static int cap(double fill)
	{
		return (int) Math.floor(AnimatedBar.top(fill, Frame.HEIGHT));
	}

	@Test
	public void onlyTheFiveDrawnStylesAreDrawnHere()
	{
		for (Style style : Style.values())
		{
			assertEquals(style.name(), Arrays.asList(DRAWN).contains(style), ExtraBars.draws(style));
		}
	}

	@Test
	public void emptyBarIsDark()
	{
		for (Style style : DRAWN)
		{
			byte[] img = ExtraBars.render(style, 0, 4.2, Side.LEFT, Frame.HEIGHT);
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				assertTrue(style.name(), rowDark(img, y));
			}
		}
	}

	@Test
	public void nothingDrawsWellAboveTheReading()
	{
		// The equalizer's columns bounce above and below the reading, so it is checked on its own.
		for (Style style : new Style[] {Style.FIZZ, Style.LIGHTNING, Style.STARFIELD, Style.VINE})
		{
			for (double fill : new double[] {0.2, 0.5, 0.9})
			{
				for (double t = 0; t < 12; t += 0.7)
				{
					byte[] img = ExtraBars.render(style, fill, t, Side.RIGHT, Frame.HEIGHT);
					for (int y = 0; y < cap(fill) - 1; y++)
					{
						assertTrue(style.name() + " " + fill + " t " + t + " row " + y, rowDark(img, y));
					}
					assertFalse(style.name(), rowDark(img, cap(fill)));
				}
			}
		}
	}

	@Test
	public void equalizerColumnsAverageToTheReading()
	{
		for (double fill : new double[] {0.3, 0.5, 0.7})
		{
			for (double t = 0; t < 10; t += 0.37)
			{
				double[] cols = ExtraBars.columns(fill, t, 31);
				double sum = 0;
				for (double c : cols)
				{
					sum += c;
				}
				assertEquals(fill, sum / cols.length, 1e-9);
			}
		}
	}

	@Test
	public void equalizerColumnsDifferAndMove()
	{
		double[] a = ExtraBars.columns(0.5, 1.0, 31);
		double[] b = ExtraBars.columns(0.5, 1.4, 31);
		assertFalse(Arrays.equals(a, b));
		double min = 1;
		double max = 0;
		for (double c : a)
		{
			min = Math.min(min, c);
			max = Math.max(max, c);
		}
		assertTrue(max - min > 0.05);
	}

	@Test
	public void eachBarKeepsMovingAtASteadyReading()
	{
		for (Style style : DRAWN)
		{
			byte[] first = ExtraBars.render(style, 0.6, 1.0, Side.LEFT, Frame.HEIGHT);
			boolean moved = false;
			for (double t = 1.1; t < 6 && !moved; t += 0.1)
			{
				moved = !Arrays.equals(first, ExtraBars.render(style, 0.6, t, Side.LEFT, Frame.HEIGHT));
			}
			assertTrue(style.name(), moved);
		}
	}

	@Test
	public void theTwoSidesDoNotPlayInStep()
	{
		for (Style style : DRAWN)
		{
			assertFalse(style.name(), Arrays.equals(ExtraBars.render(style, 0.6, 2.0, Side.LEFT, Frame.HEIGHT),
				ExtraBars.render(style, 0.6, 2.0, Side.RIGHT, Frame.HEIGHT)));
		}
	}

	@Test
	public void lightningBoltRunsFromTheBottomToTheTop()
	{
		for (double t = 0; t < 5; t += 0.2)
		{
			byte[] img = ExtraBars.render(Style.LIGHTNING, 0.7, t, Side.LEFT, Frame.HEIGHT);
			for (int y = cap(0.7) + 1; y < Frame.HEIGHT; y++)
			{
				int brightest = 0;
				for (int x = 0; x < Frame.WIDTH; x++)
				{
					brightest = Math.max(brightest, at(img, x, y));
				}
				assertTrue("t " + t + " row " + y, brightest >= 110);
			}
		}
	}

	@Test
	public void fizzHasMoreBubblesWhenFuller()
	{
		int few = 0;
		int many = 0;
		for (double t = 0; t < 20; t += 0.3)
		{
			few += bubbles(ExtraBars.fizz(0.15, t, 31, Frame.HEIGHT), 0.15);
			many += bubbles(ExtraBars.fizz(0.95, t, 31, Frame.HEIGHT), 0.95);
		}
		assertTrue(few + " vs " + many, many > few);
	}

	/** Bright pixels below row cap(fill) + 1: rising bubbles. */
	private static int bubbles(byte[] img, double fill)
	{
		int n = 0;
		for (int y = cap(fill) + 1; y < Frame.HEIGHT; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				if (at(img, x, y) >= 200)
				{
					n++;
				}
			}
		}
		return n;
	}

	@Test
	public void vineTipMarksTheReadingAndFlowersNearFull()
	{
		byte[] half = ExtraBars.vine(0.5, 1.0, 31, Frame.HEIGHT);
		int top = cap(0.5);
		assertTrue(at(half, ExtraBars.stem(top, 31), top) >= 200);
		assertTrue(rowDark(half, top - 1));
		byte[] full = ExtraBars.vine(0.9, 1.0, 31, Frame.HEIGHT);
		assertTrue(at(full, ExtraBars.stem(cap(0.9), 31), cap(0.9) - 1) > 0);
	}

	@Test
	public void shortPanelsStayInsideTheirRows()
	{
		for (Style style : DRAWN)
		{
			for (int rows : new int[] {GpuSplit.PANEL_ROWS, BarLabel.BAR_ROWS, 3})
			{
				for (double t = 0; t < 6; t += 0.45)
				{
					byte[] img = ExtraBars.render(style, 0.8, t, Side.LEFT, rows);
					for (int y = rows; y < Frame.HEIGHT; y++)
					{
						assertTrue(style.name() + " rows " + rows, rowDark(img, y));
					}
				}
			}
		}
	}

	@Test
	public void starfieldAndVineHaveNoBackground()
	{
		for (Style style : new Style[] {Style.STARFIELD, Style.VINE})
		{
			for (double t = 0; t < 30; t += 1.7)
			{
				byte[] img = ExtraBars.render(style, 0.7, t, Side.LEFT, Frame.HEIGHT);
				int dark = 0;
				int inside = 0;
				for (int y = cap(0.7) + 1; y < Frame.HEIGHT; y++)
				{
					for (int x = 0; x < Frame.WIDTH; x++)
					{
						inside++;
						if (at(img, x, y) == 0)
						{
							dark++;
						}
					}
				}
				assertTrue(style.name() + " " + dark + " of " + inside, dark > inside * 6 / 10);
			}
		}
	}

	@Test
	public void starsShimmerSlowly()
	{
		for (int i = 0; i < ExtraBars.STARS; i++)
		{
			for (double t = 0; t < 120; t += 0.1)
			{
				int[] now = ExtraBars.star(i, t, 31, Frame.HEIGHT);
				int[] next = ExtraBars.star(i, t + 0.1, 31, Frame.HEIGHT);
				if (now[0] == next[0] && now[1] == next[1])
				{
					assertTrue("star " + i + " t " + t, Math.abs(now[2] - next[2]) <= 20);
				}
				else
				{
					// It only moves once it has faded out.
					assertTrue("star " + i + " t " + t, now[2] <= 15);
				}
			}
		}
	}

	@Test
	public void eachStarIsReplacedNowAndThen()
	{
		for (int i = 0; i < ExtraBars.STARS; i++)
		{
			int[] first = ExtraBars.star(i, 0, 31, Frame.HEIGHT);
			int moves = 0;
			int[] last = first;
			for (double t = 1; t < 200; t += 1)
			{
				int[] now = ExtraBars.star(i, t, 31, Frame.HEIGHT);
				if (now[0] != last[0] || now[1] != last[1])
				{
					moves++;
				}
				last = now;
			}
			assertTrue("star " + i + " moved " + moves, moves >= 1 && moves <= 6);
		}
	}
}
