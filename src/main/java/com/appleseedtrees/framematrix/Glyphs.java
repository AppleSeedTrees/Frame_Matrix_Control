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
}
