package com.appleseedtrees.framematrix;

import java.util.HashMap;
import java.util.Map;

/** Fonts and pixel helpers shared by the clocks and the dates. */
final class ClockArt
{
	static final int W = Frame.WIDTH;
	static final int H = Frame.HEIGHT;

	/** 4x7 digits: two fit side by side across a module with one column between. */
	private static final String[][] BIG = {
		{"0110", "1001", "1001", "1001", "1001", "1001", "0110"},
		{"0010", "0110", "0010", "0010", "0010", "0010", "0111"},
		{"0110", "1001", "0001", "0010", "0100", "1000", "1111"},
		{"1110", "0001", "0001", "0110", "0001", "0001", "1110"},
		{"0011", "0101", "1001", "1111", "0001", "0001", "0001"},
		{"1111", "1000", "1110", "0001", "0001", "1001", "0110"},
		{"0110", "1000", "1000", "1110", "1001", "1001", "0110"},
		{"1111", "0001", "0010", "0010", "0100", "0100", "0100"},
		{"0110", "1001", "1001", "0110", "1001", "1001", "0110"},
		{"0110", "1001", "1001", "0111", "0001", "0001", "0110"},
	};
	static final int BIG_W = 4;
	static final int BIG_H = 7;

	/** 3x5 digits. */
	private static final String[][] SMALL = {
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

	/** 3x5 capitals for the weekday and month names. */
	private static final Map<Character, String[]> LETTERS = new HashMap<>();

	static
	{
		LETTERS.put('A', new String[] {"010", "101", "111", "101", "101"});
		LETTERS.put('C', new String[] {"111", "100", "100", "100", "111"});
		LETTERS.put('D', new String[] {"110", "101", "101", "101", "110"});
		LETTERS.put('E', new String[] {"111", "100", "111", "100", "111"});
		LETTERS.put('F', new String[] {"111", "100", "111", "100", "100"});
		LETTERS.put('H', new String[] {"101", "101", "111", "101", "101"});
		LETTERS.put('J', new String[] {"001", "001", "001", "101", "111"});
		LETTERS.put('L', new String[] {"100", "100", "100", "100", "111"});
		LETTERS.put('M', new String[] {"101", "111", "111", "101", "101"});
		LETTERS.put('N', new String[] {"101", "111", "111", "111", "101"});
		LETTERS.put('O', new String[] {"111", "101", "101", "101", "111"});
		LETTERS.put('P', new String[] {"111", "101", "111", "100", "100"});
		LETTERS.put('R', new String[] {"110", "101", "110", "101", "101"});
		LETTERS.put('S', new String[] {"111", "100", "111", "001", "111"});
		LETTERS.put('T', new String[] {"111", "010", "010", "010", "010"});
		LETTERS.put('U', new String[] {"101", "101", "101", "101", "111"});
		LETTERS.put('W', new String[] {"101", "101", "111", "111", "101"});
		LETTERS.put('Y', new String[] {"101", "101", "010", "010", "010"});
	}

	private ClockArt()
	{
	}

	/** Light a pixel to at least this level; pixels off the module are ignored. */
	static void set(byte[] img, int x, int y, int level)
	{
		if (x < 0 || x >= W || y < 0 || y >= H || level <= 0)
		{
			return;
		}
		int i = Frame.index(x, y);
		if ((img[i] & 0xFF) < level)
		{
			img[i] = (byte) Math.min(255, level);
		}
	}

	static void set(byte[] img, double x, double y, int level)
	{
		set(img, (int) Math.round(x), (int) Math.round(y), level);
	}

	static void row(byte[] img, int y, int x0, int x1, int level)
	{
		for (int x = x0; x <= x1; x++)
		{
			set(img, x, y, level);
		}
	}

	private static void glyph(byte[] img, String[] g, int left, int top, int level, int clipTop, int clipBottom)
	{
		for (int r = 0; r < g.length; r++)
		{
			int y = top + r;
			if (y < clipTop || y >= clipBottom)
			{
				continue;
			}
			for (int c = 0; c < g[r].length(); c++)
			{
				if (g[r].charAt(c) == '1')
				{
					set(img, left + c, y, level);
				}
			}
		}
	}

	static void big(byte[] img, int digit, int left, int top, int level)
	{
		glyph(img, BIG[digit], left, top, level, 0, H);
	}

	/** A big digit drawn only inside rows clipTop .. clipBottom - 1, for the flip clock's roll. */
	static void bigClipped(byte[] img, int digit, int left, int top, int level, int clipTop, int clipBottom)
	{
		glyph(img, BIG[digit], left, top, level, clipTop, clipBottom);
	}

	/** Two big digits across the whole module, such as 09. */
	static void bigPair(byte[] img, int value, int top, int level)
	{
		big(img, value / 10 % 10, 0, top, level);
		big(img, value % 10, 5, top, level);
	}

	static void small(byte[] img, int digit, int left, int top, int level)
	{
		glyph(img, SMALL[digit], left, top, level, 0, H);
	}

	/** Two small digits centred on the module, such as 42. */
	static void smallPair(byte[] img, int value, int top, int level)
	{
		small(img, value / 10 % 10, 1, top, level);
		small(img, value % 10, 5, top, level);
	}

	/** Two capitals centred on the module, such as SU; unknown letters are left blank. */
	static void word(byte[] img, String text, int top, int level)
	{
		int left = 1;
		for (int i = 0; i < text.length(); i++)
		{
			String[] g = LETTERS.get(Character.toUpperCase(text.charAt(i)));
			if (g != null)
			{
				glyph(img, g, left + i * 4, top, level, 0, H);
			}
		}
	}

	/** Whether every letter of the text can be drawn. */
	static boolean canDraw(String text)
	{
		for (int i = 0; i < text.length(); i++)
		{
			if (!LETTERS.containsKey(Character.toUpperCase(text.charAt(i))))
			{
				return false;
			}
		}
		return true;
	}
}
