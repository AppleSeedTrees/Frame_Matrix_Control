package com.appleseedtrees.framematrix;

import java.time.LocalTime;

/** Draws the time as hours over minutes, with a seconds bar along the bottom. */
final class ClockFace
{
	/** 3x5 digits, one string per row. */
	private static final String[][] DIGITS = {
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
	private static final int SCALE_Y = 2;

	private ClockFace()
	{
	}

	static byte[] render(LocalTime time)
	{
		byte[] img = new byte[Frame.PIXELS];
		drawPair(img, time.getHour(), 4);
		drawPair(img, time.getMinute(), 18);
		int lit = time.getSecond() * Frame.WIDTH / 60;
		for (int x = 0; x <= lit && x < Frame.WIDTH; x++)
		{
			img[Frame.index(x, Frame.HEIGHT - 2)] = (byte) 90;
		}
		return img;
	}

	private static void drawPair(byte[] img, int value, int top)
	{
		drawDigit(img, value / 10, 1, top);
		drawDigit(img, value % 10, 5, top);
	}

	private static void drawDigit(byte[] img, int digit, int left, int top)
	{
		String[] rows = DIGITS[digit];
		for (int y = 0; y < rows.length; y++)
		{
			for (int x = 0; x < 3; x++)
			{
				if (rows[y].charAt(x) != '1')
				{
					continue;
				}
				for (int dy = 0; dy < SCALE_Y; dy++)
				{
					img[Frame.index(left + x, top + y * SCALE_Y + dy)] = (byte) 255;
				}
			}
		}
	}
}
