package com.appleseedtrees.framematrix;

/** A 3x5 digit font for the 9-wide modules. */
final class Digits
{
	/** One string per row; '1' is lit. */
	private static final String[][] GLYPHS = {
		{"111", "101", "101", "101", "111"},
		{"010", "110", "010", "010", "111"},
		{"111", "001", "111", "100", "111"},
		{"111", "001", "111", "001", "111"},
		{"101", "101", "111", "001", "001"},
		{"111", "100", "111", "001", "111"},
		{"111", "100", "111", "101", "111"},
		{"111", "001", "010", "010", "010"},
		{"111", "101", "111", "101", "111"},
		{"111", "101", "111", "001", "111"},
	};

	static final int WIDTH = 3;
	static final int HEIGHT = 5;

	private Digits()
	{
	}

	/** Draw one digit with its top-left at (left, top), each row repeated scaleY times. */
	static void draw(byte[] img, int digit, int left, int top, int scaleY, int level)
	{
		String[] rows = GLYPHS[digit];
		for (int y = 0; y < HEIGHT; y++)
		{
			for (int x = 0; x < WIDTH; x++)
			{
				if (rows[y].charAt(x) != '1')
				{
					continue;
				}
				for (int dy = 0; dy < scaleY; dy++)
				{
					img[Frame.index(left + x, top + y * scaleY + dy)] = (byte) level;
				}
			}
		}
	}

	/** "--": no reading. */
	static void drawDashes(byte[] img, int top, int scaleY, int level)
	{
		for (int x : new int[]{1, 2, 3, 5, 6, 7})
		{
			for (int dy = 0; dy < scaleY; dy++)
			{
				img[Frame.index(x, top + 2 * scaleY + dy)] = (byte) level;
			}
		}
	}

	/** Two digits side by side in columns 1-3 and 5-7. */
	static void drawPair(byte[] img, int value, int top, int scaleY, int level)
	{
		draw(img, value / 10 % 10, 1, top, scaleY, level);
		draw(img, value % 10, 5, top, scaleY, level);
	}
}
