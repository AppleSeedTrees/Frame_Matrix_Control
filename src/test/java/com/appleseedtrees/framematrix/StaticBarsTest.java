package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** The ten still bars: Pillar, Segments, Thermometer, Glass tube, Gradient, Bricks, Dots, Zones, 3D column and Tower. */
public class StaticBarsTest
{
	private static List<Style> still()
	{
		List<Style> out = new ArrayList<>();
		for (Style s : Style.values())
		{
			if (StaticBars.draws(s))
			{
				out.add(s);
			}
		}
		return out;
	}

	private static int lit(byte[] img, int fromRow, int toRow)
	{
		return lit(img, fromRow, toRow, 0);
	}

	/** Pixels brighter than {@code above} in rows fromRow .. toRow - 1. */
	private static int lit(byte[] img, int fromRow, int toRow, int above)
	{
		int n = 0;
		for (int y = fromRow; y < toRow; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				n += (img[Frame.index(x, y)] & 0xFF) > above ? 1 : 0;
			}
		}
		return n;
	}

	@Test
	public void thereAreTenAndTheyAreNamedForTheWindow()
	{
		assertEquals(10, still().size());
		assertEquals("Pillar", Style.PILLAR.toString());
		assertEquals("3D column", Style.COLUMN_3D.toString());
		assertEquals(Style.GLASS_TUBE, Style.parse("glass_tube", Style.DASHBOARD));
	}

	@Test
	public void aHigherReadingLightsMoreOfTheBar()
	{
		// Counting only bright pixels, so the dim guides that always show don't count.
		for (Style style : still())
		{
			int low = lit(StaticBars.render(style, 0.2, Frame.HEIGHT), 0, Frame.HEIGHT, 120);
			int high = lit(StaticBars.render(style, 0.8, Frame.HEIGHT), 0, Frame.HEIGHT, 120);
			assertTrue(style + ": " + low + " then " + high, high > low);
		}
	}

	@Test
	public void theBrightPartStopsAtTheLevel()
	{
		// Above the level only dim guides may show (the tube, ticks, faint segments, zone marks),
		// apart from the tower's tip just above it.
		for (Style style : still())
		{
			byte[] img = StaticBars.render(style, 0.5, Frame.HEIGHT);
			int cap = (int) Math.floor(AnimatedBar.top(0.5, Frame.HEIGHT));
			for (int y = 0; y < cap - 1; y++)
			{
				for (int x = 0; x < Frame.WIDTH; x++)
				{
					int v = img[Frame.index(x, y)] & 0xFF;
					assertTrue(style + " at " + x + "," + y + " is " + v, v <= 120);
				}
			}
			assertTrue(style + " lights its bar", lit(img, cap, Frame.HEIGHT) > 10);
		}
	}

	@Test
	public void stillBarsFitShortPanels()
	{
		// Under an icon, in the GPU split and in a tiny panel, nothing is drawn below the panel.
		for (Style style : still())
		{
			for (int rows : new int[] {BarLabel.BAR_ROWS, GpuSplit.PANEL_ROWS, 4, 2})
			{
				for (double fill = 0; fill <= 1; fill += 0.1)
				{
					byte[] img = StaticBars.render(style, fill, rows);
					assertEquals(style + " rows " + rows, 0, lit(img, rows, Frame.HEIGHT));
				}
			}
		}
	}

	@Test
	public void fullAndEmptyAreDifferent()
	{
		for (Style style : still())
		{
			int empty = lit(StaticBars.render(style, 0, Frame.HEIGHT), 0, Frame.HEIGHT, 120);
			int full = lit(StaticBars.render(style, 1, Frame.HEIGHT), 0, Frame.HEIGHT, 120);
			assertTrue(style + ": empty " + empty + ", full " + full, full > empty);
		}
	}
}
