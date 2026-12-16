package com.appleseedtrees.framematrix;

/** Tiny bitmaps for the app's own identify screen. */
final class Glyphs
{
	private static final String[] L = {
		"11000", "11000", "11000", "11000", "11000", "11000", "11111", "11111",
	};
	private static final String[] R = {
		"11110", "11011", "11011", "11110", "11100", "11110", "11011", "11011",
	};

	/** 3x5 letters for labels, in the same style as {@link Digits}. */
	private static final String[] SMALL_D = {"110", "101", "101", "101", "110"};
	private static final String[] SMALL_I = {"111", "010", "010", "010", "111"};

	private Glyphs()
	{
	}

	/** A 5x8 letter scaled to fill most of the 9x34 module. */
	static byte[] bigLetter(char c)
	{
		String[] g = c == 'L' ? L : R;
		byte[] img = new byte[Frame.PIXELS];
		int sx = 1;
		int sy = 3;
		int ox = 2;
		int oy = (Frame.HEIGHT - g.length * sy) / 2;
		for (int gy = 0; gy < g.length; gy++)
		{
			for (int gx = 0; gx < g[gy].length(); gx++)
			{
				if (g[gy].charAt(gx) != '1')
				{
					continue;
				}
				for (int dy = 0; dy < sy; dy++)
				{
					img[Frame.index(ox + gx * sx, oy + gy * sy + dy)] = (byte) 255;
				}
			}
		}
		return img;
	}

	/** Draw a 3x5 label letter ('D' or 'I') with its top-left at (left, top). */
	static void smallLetter(byte[] img, char c, int left, int top, int level)
	{
		String[] g = c == 'D' ? SMALL_D : SMALL_I;
		for (int y = 0; y < g.length; y++)
		{
			for (int x = 0; x < 3; x++)
			{
				if (g[y].charAt(x) == '1')
				{
					img[Frame.index(left + x, top + y)] = (byte) level;
				}
			}
		}
	}
}
