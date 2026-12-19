package com.appleseedtrees.framematrix;

/**
 * Ten still bar styles: Pillar, Segments, Thermometer, Glass tube, Gradient,
 * Bricks, Dots, Zones, 3D column and Tower. Nothing in them moves but the
 * level, so they are calm to look at and cheap to draw. Like the animated
 * bars, the bar's top is {@link AnimatedBar#top(double, int)}, so the peak
 * line lines up the same way.
 */
final class StaticBars
{
	/** Light and shade across the 3D column, left to right. */
	private static final int[] ROUND = {0, 255, 225, 195, 165, 125, 90, 60, 0};

	private StaticBars()
	{
	}

	/** Whether this class draws the style. */
	static boolean draws(Style style)
	{
		switch (style)
		{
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
				return true;
			default:
				return false;
		}
	}

	/**
	 * @param style one of the styles {@link #draws(Style)} accepts
	 * @param fill  reading, 0..1
	 * @param rows  panel height; rows 0 .. rows - 1 are drawn
	 */
	static byte[] render(Style style, double fill, int rows)
	{
		int h = Math.max(2, Math.min(Frame.HEIGHT, rows));
		fill = Math.max(0, Math.min(1, fill));
		byte[] img = new byte[Frame.PIXELS];
		// The bar's top row; below the module when the reading is zero.
		int cap = fill <= 0 ? h : (int) Math.floor(AnimatedBar.top(fill, h));
		switch (style)
		{
			case PILLAR:
				pillar(img, cap, h);
				break;
			case SEGMENTS:
				segments(img, cap, h);
				break;
			case THERMOMETER:
				thermometer(img, cap, h);
				break;
			case GLASS_TUBE:
				glassTube(img, cap, h);
				break;
			case GRADIENT:
				gradient(img, cap, h);
				break;
			case BRICKS:
				bricks(img, cap, h);
				break;
			case DOTS:
				dots(img, cap, h);
				break;
			case ZONES:
				zones(img, cap, h);
				break;
			case COLUMN_3D:
				column3d(img, cap, h);
				break;
			case TOWER:
				tower(img, cap, h);
				break;
			default:
				throw new IllegalArgumentException("Not a still bar: " + style);
		}
		return img;
	}

	/** A column with a wide capital at the level, a wide base and two grooves down its shaft. */
	static void pillar(byte[] img, int cap, int h)
	{
		if (cap >= h)
		{
			return;
		}
		for (int y = cap; y < h; y++)
		{
			for (int x = 1; x < Frame.WIDTH - 1; x++)
			{
				set(img, x, y, h, 170);
			}
		}
		if (h - cap < 6)
		{
			// Too short for a capital and a base: just the top line.
			row(img, cap, 0, Frame.WIDTH - 1, h, 255);
			return;
		}
		row(img, cap, 0, Frame.WIDTH - 1, h, 255);
		row(img, cap + 1, 0, Frame.WIDTH - 1, h, 200);
		row(img, h - 2, 0, Frame.WIDTH - 1, h, 140);
		row(img, h - 1, 0, Frame.WIDTH - 1, h, 200);
		for (int y = cap + 2; y < h - 2; y++)
		{
			put(img, 3, y, h, 70);
			put(img, 5, y, h, 70);
		}
	}

	/** Blocks two rows tall with a gap between, like a stereo meter; the unlit blocks glow faintly. */
	static void segments(byte[] img, int cap, int h)
	{
		for (int y = 0; y < h; y++)
		{
			if ((h - 1 - y) % 3 == 2)
			{
				continue;
			}
			row(img, y, 1, Frame.WIDTH - 2, h, y >= cap ? 220 : 18);
		}
	}

	/** A thin tube with a bulb at the bottom and a tick at each quarter. */
	static void thermometer(byte[] img, int cap, int h)
	{
		if (h < 14)
		{
			// No room for a bulb: a plain three-wide tube.
			for (int y = Math.max(0, cap); y < h; y++)
			{
				row(img, y, 3, 5, h, 230);
			}
			return;
		}
		int bulbTop = h - 5;
		for (int y = 1; y < bulbTop; y++)
		{
			set(img, 2, y, h, 40);
			set(img, 6, y, h, 40);
		}
		for (int y = Math.max(1, cap); y < bulbTop; y++)
		{
			row(img, y, 3, 5, h, 230);
		}
		double cy = h - 2.5;
		for (int y = bulbTop - 1; y < h; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				if ((x - 4) * (x - 4) + (y - cy) * (y - cy) <= 10)
				{
					set(img, x, y, h, 255);
				}
			}
		}
		for (int q = 1; q <= 4; q++)
		{
			int y = (int) Math.round(AnimatedBar.top(q / 4.0, h));
			if (y < bulbTop - 1)
			{
				set(img, 7, y, h, 90);
				set(img, 8, y, h, 90);
			}
		}
	}

	/** A faint outline of the whole bar, filled up to the level, so the empty part still shows. */
	static void glassTube(byte[] img, int cap, int h)
	{
		for (int y = 1; y < h; y++)
		{
			set(img, 0, y, h, 60);
			set(img, Frame.WIDTH - 1, y, h, 60);
		}
		row(img, 1, 0, Frame.WIDTH - 1, h, 60);
		row(img, h - 1, 0, Frame.WIDTH - 1, h, 60);
		for (int y = Math.max(2, cap); y < h - 1; y++)
		{
			row(img, y, 2, Frame.WIDTH - 3, h, 230);
		}
	}

	/** Full width, brightest at the level and fading toward the bottom. */
	static void gradient(byte[] img, int cap, int h)
	{
		int span = Math.max(1, h - 1 - cap);
		for (int y = cap; y < h; y++)
		{
			int v = (int) Math.round(60 + 195 * (1 - (y - cap) / (double) span));
			row(img, y, 0, Frame.WIDTH - 1, h, v);
		}
	}

	/** A wall of staggered bricks, built up to the level. */
	static void bricks(byte[] img, int cap, int h)
	{
		for (int y = cap; y < h; y++)
		{
			int fromBottom = h - 1 - y;
			int course = fromBottom / 3;
			boolean mortar = fromBottom % 3 == 2;
			int offset = course % 2 == 1 ? 2 : 0;
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				boolean joint = (x + offset) % 5 == 4;
				set(img, x, y, h, mortar || joint ? 40 : 200);
			}
		}
	}

	/** An even grid of dots, one pixel apart, up to the level. */
	static void dots(byte[] img, int cap, int h)
	{
		for (int y = cap; y < h; y++)
		{
			if ((h - 1 - y) % 2 != 0)
			{
				continue;
			}
			for (int x = 0; x < Frame.WIDTH; x += 2)
			{
				set(img, x, y, h, 240);
			}
		}
	}

	/** Dim up to 60 %, brighter up to 85 %, brightest above, with a mark where each zone starts. */
	static void zones(byte[] img, int cap, int h)
	{
		int warm = (int) Math.round(AnimatedBar.top(0.6, h));
		int hot = (int) Math.round(AnimatedBar.top(0.85, h));
		for (int y = cap; y < h; y++)
		{
			int v = y > warm ? 90 : y > hot ? 170 : 255;
			row(img, y, 1, Frame.WIDTH - 2, h, v);
		}
		for (int y : new int[] {warm, hot})
		{
			set(img, 0, y, h, 120);
			set(img, Frame.WIDTH - 1, y, h, 120);
		}
	}

	/** Lit on the left and shaded on the right, so the column looks round. */
	static void column3d(byte[] img, int cap, int h)
	{
		for (int y = cap; y < h; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				if (ROUND[x] > 0)
				{
					set(img, x, y, h, y == cap ? 255 : ROUND[x]);
				}
			}
		}
	}

	/** Wide at the bottom and narrower as it climbs, with a light at the tip. */
	static void tower(byte[] img, int cap, int h)
	{
		if (cap >= h)
		{
			return;
		}
		int mid = Frame.WIDTH / 2;
		for (int y = cap; y < h; y++)
		{
			double up = (h - 1 - y) / (double) Math.max(1, h - 2);
			int half = Math.max(1, mid - (int) Math.round(up * 3));
			row(img, y, mid - half, mid + half, h, 200);
		}
		set(img, mid, cap - 1, h, 255);
	}

	private static void row(byte[] img, int y, int x0, int x1, int h, int level)
	{
		for (int x = x0; x <= x1; x++)
		{
			set(img, x, y, h, level);
		}
	}

	/** Light a pixel to at least this level; pixels off the panel are ignored. */
	private static void set(byte[] img, int x, int y, int h, int level)
	{
		if (x < 0 || x >= Frame.WIDTH || y < 0 || y >= h)
		{
			return;
		}
		int i = Frame.index(x, y);
		if ((img[i] & 0xFF) < level)
		{
			img[i] = (byte) Math.min(255, level);
		}
	}

	/** Set a pixel to exactly this level, darker or not (for the pillar's grooves). */
	private static void put(byte[] img, int x, int y, int h, int level)
	{
		if (x < 0 || x >= Frame.WIDTH || y < 0 || y >= h)
		{
			return;
		}
		img[Frame.index(x, y)] = (byte) level;
	}
}
