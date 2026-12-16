package com.appleseedtrees.framematrix;

/**
 * Two related readings on one module, mirrored from the middle: the outgoing
 * one (upload, disk write) grows up toward a small up arrow at the top, the
 * incoming one (download, disk read) grows down toward a down arrow at the
 * bottom. Two dark rows in the middle keep the bars apart. Each bar's tip
 * carries its fractional part, so the bars glide.
 */
final class MirrorBars
{
	/** Rows each bar can use: from the middle to just inside the arrows. */
	static final int BAR_ROWS = 13;
	/** The top bar's first row; it grows up from here. */
	static final int TOP_START = Frame.HEIGHT / 2 - 2;
	/** The bottom bar's first row; it grows down from here. The two rows between stay dark. */
	static final int BOTTOM_START = Frame.HEIGHT / 2 + 1;
	static final int TIP = 230;
	static final int BODY_NEAR_TIP = 150;
	static final int BODY_AT_MIDDLE = 60;
	/** Faint ticks at both edges of the middle, so a quiet link still shows where the bars start. */
	static final int BASELINE = 18;
	/** The dimmest a bar's partly covered tip row gets, so a trickle still shows. */
	static final int MIN_PART = 20;
	static final int ARROW_LEVEL = 110;
	static final int OFF_LEVEL = 40;

	private static final String[] UP = {"010", "101"};
	private static final String[] DOWN = {"101", "010"};

	private MirrorBars()
	{
	}

	/**
	 * @param top    outgoing fill 0..1, or -1 when there is no reading
	 * @param bottom incoming fill 0..1, or -1 when there is no reading
	 */
	static byte[] render(double top, double bottom)
	{
		byte[] img = new byte[Frame.PIXELS];
		for (int x : new int[]{0, Frame.WIDTH - 1})
		{
			img[Frame.index(x, TOP_START + 1)] = (byte) BASELINE;
			img[Frame.index(x, BOTTOM_START - 1)] = (byte) BASELINE;
		}
		bar(img, top, -1);
		bar(img, bottom, +1);
		arrow(img, UP, 0, top < 0);
		arrow(img, DOWN, Frame.HEIGHT - 2, bottom < 0);
		return img;
	}

	/** One bar growing away from the middle: up for dir -1, down for dir +1. */
	private static void bar(byte[] img, double fill, int dir)
	{
		if (fill < 0)
		{
			return;
		}
		double length = Math.max(0, Math.min(1, fill)) * BAR_ROWS;
		int whole = (int) Math.floor(length);
		double part = length - whole;
		int start = dir < 0 ? TOP_START : BOTTOM_START;
		for (int k = 0; k < whole; k++)
		{
			int y = start + dir * k;
			boolean tip = k == whole - 1 && part < 0.25;
			double t = whole <= 1 ? 1 : k / (double) (whole - 1);
			int level = tip ? TIP : (int) Math.round(BODY_AT_MIDDLE + (BODY_NEAR_TIP - BODY_AT_MIDDLE) * t);
			row(img, y, level);
		}
		if (part > 0 && whole < BAR_ROWS)
		{
			row(img, start + dir * whole, Math.max(MIN_PART, (int) Math.round(TIP * part)));
		}
	}

	private static void row(byte[] img, int y, int level)
	{
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			img[Frame.index(x, y)] = (byte) level;
		}
	}

	private static void arrow(byte[] img, String[] glyph, int top, boolean off)
	{
		int left = (Frame.WIDTH - 3) / 2;
		for (int y = 0; y < glyph.length; y++)
		{
			for (int x = 0; x < 3; x++)
			{
				if (glyph[y].charAt(x) == '1')
				{
					img[Frame.index(left + x, top + y)] = (byte) (off ? OFF_LEVEL : ARROW_LEVEL);
				}
			}
		}
	}
}
