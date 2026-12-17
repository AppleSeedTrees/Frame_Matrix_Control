package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** The bar styles that play an animation inside a rising and falling bar. */
public class AnimatedBarTest
{
	private static final Style[] ANIMATED = {Style.HELIX, Style.CLOUDS, Style.STRIPES, Style.PLASMA, Style.WAVES};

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

	/** The highest row with anything lit, or -1. */
	private static int topLit(byte[] img, int rows)
	{
		for (int y = 0; y < rows; y++)
		{
			if (!rowDark(img, y))
			{
				return y;
			}
		}
		return -1;
	}

	@Test
	public void theFiveAnimatedStylesNameTheirAnimation()
	{
		assertEquals(Animation.HELIX, Style.HELIX.animation());
		assertEquals(Animation.CLOUDS, Style.CLOUDS.animation());
		assertEquals(Animation.STRIPES, Style.STRIPES.animation());
		assertEquals(Animation.PLASMA, Style.PLASMA.animation());
		assertEquals(Animation.WAVES, Style.WAVES.animation());
		assertNull(Style.FLAMES.animation());
		assertNull(Style.DASHBOARD.animation());
		assertNull(Style.RAIN.animation());
		assertNull(Style.WATERFALL.animation());
	}

	@Test
	public void savedStyleNamesReadBack()
	{
		for (Style style : Style.values())
		{
			assertEquals(style, Style.parse(style.name(), Style.FLAMES));
			assertEquals(style, Style.parse(style.name().toLowerCase(), Style.FLAMES));
		}
	}

	@Test
	public void emptyBarIsDark()
	{
		for (Style style : ANIMATED)
		{
			byte[] img = AnimatedBar.render(style.animation(), 0, 3.0, Side.LEFT, Frame.HEIGHT);
			assertEquals(style.name(), -1, topLit(img, Frame.HEIGHT));
		}
	}

	@Test
	public void barTopRisesWithTheReading()
	{
		for (Style style : ANIMATED)
		{
			int last = Frame.HEIGHT;
			for (double fill = 0.1; fill <= 1.0001; fill += 0.1)
			{
				byte[] img = AnimatedBar.render(style.animation(), fill, 5.0, Side.RIGHT, Frame.HEIGHT);
				int top = topLit(img, Frame.HEIGHT);
				assertEquals(style.name() + " at " + fill, (int) Math.floor(AnimatedBar.top(fill, Frame.HEIGHT)), top);
				assertTrue(style.name() + " at " + fill, top <= last);
				last = top;
			}
			assertEquals(AnimatedBar.HEADROOM, last);
		}
	}

	@Test
	public void insideTheBarEveryPixelGlowsAndAboveItNothingDoes()
	{
		for (Style style : ANIMATED)
		{
			for (double t = 0; t < 10; t += 1.3)
			{
				byte[] img = AnimatedBar.render(style.animation(), 0.6, t, Side.LEFT, Frame.HEIGHT);
				int cap = (int) Math.floor(AnimatedBar.top(0.6, Frame.HEIGHT));
				for (int y = 0; y < cap; y++)
				{
					assertTrue(rowDark(img, y));
				}
				for (int y = cap; y < Frame.HEIGHT; y++)
				{
					for (int x = 0; x < Frame.WIDTH; x++)
					{
						assertTrue(style.name() + " " + x + "," + y, at(img, x, y) >= AnimatedBar.floor(style.animation()));
					}
				}
			}
		}
	}

	@Test
	public void theAnimationKeepsPlayingInsideASteadyBar()
	{
		for (Style style : ANIMATED)
		{
			byte[] first = AnimatedBar.render(style.animation(), 0.7, 1.0, Side.LEFT, Frame.HEIGHT);
			boolean moved = false;
			for (double t = 1.5; t < 8 && !moved; t += 0.5)
			{
				moved = !Arrays.equals(first, AnimatedBar.render(style.animation(), 0.7, t, Side.LEFT, Frame.HEIGHT));
			}
			assertTrue(style.name(), moved);
		}
	}

	@Test
	public void shortPanelsStayInsideTheirRows()
	{
		for (Style style : ANIMATED)
		{
			for (int rows : new int[] {GpuSplit.PANEL_ROWS, BarLabel.BAR_ROWS, 2})
			{
				byte[] img = AnimatedBar.render(style.animation(), 1.0, 2.0, Side.RIGHT, rows);
				for (int y = rows; y < Frame.HEIGHT; y++)
				{
					assertTrue(style.name() + " rows " + rows, rowDark(img, y));
				}
				assertFalse(rowDark(img, rows - 1));
			}
		}
	}

	@Test
	public void gpuSplitDrawsEveryStyle()
	{
		for (Style style : Style.values())
		{
			byte[] panel = GpuSplit.panel(style, GpuSplit.Card.of(0.5), 1.0);
			assertTrue(style.name(), panel != null);
			boolean lit = false;
			for (int y = 0; y < GpuSplit.PANEL_ROWS; y++)
			{
				lit |= !rowDark(panel, y);
			}
			assertTrue(style.name(), lit);
		}
	}

	@Test
	public void helixPlaysOnADarkBackgroundLikeTheAnimation()
	{
		assertEquals(0, AnimatedBar.floor(Animation.HELIX));
		byte[] img = AnimatedBar.render(Animation.HELIX, 1.0, 3.0, Side.LEFT, Frame.HEIGHT);
		byte[] art = Animation.HELIX.render(3.0, Side.LEFT);
		int dark = 0;
		for (int y = AnimatedBar.HEADROOM + 1; y < Frame.HEIGHT; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertEquals(at(art, x, y), at(img, x, y));
				if (at(img, x, y) == 0)
				{
					dark++;
				}
			}
		}
		assertTrue(dark > 0);
	}
}
