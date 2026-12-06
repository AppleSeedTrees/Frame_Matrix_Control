package com.appleseedtrees.framematrix;

/**
 * Memory use in the style of a 90s car's digital dashboard: a two-digit
 * percentage at the top, and under it a stack of segments, each flush to the
 * right edge and longer than the one below, so the lit segments form a solid
 * wedge that widens to the left as it climbs. Unlit segments are thin and glow
 * faintly, like an LCD's unpowered segments. Above 90 % the readout blinks.
 */
final class DashMeter
{
	static final int SEGMENTS = 11;
	/** Bottom row of the lowest segment. Each segment has two rows: lit ones fill both, unlit ones show one. */
	private static final int BASE_ROW = Frame.HEIGHT - 1;
	private static final int LIT = 230;
	private static final int GHOST = 1;

	private DashMeter()
	{
	}

	/** Columns lit by segment i (0 = bottom): 1 at the bottom, the full 9 at the top. */
	static int segmentLength(int i)
	{
		return 1 + (int) Math.round(i * (Frame.WIDTH - 1) / (double) (SEGMENTS - 1));
	}

	static int litSegments(double used)
	{
		return (int) Math.round(Math.max(0, Math.min(1, used)) * SEGMENTS);
	}

	/** Memory-style call: the number is the percentage. */
	static byte[] render(double used, double seconds)
	{
		return render(used, (int) Math.min(99, Math.round(Math.max(0, used) * 100)), seconds);
	}

	/**
	 * @param used    bar fill, 0..1
	 * @param number  two-digit readout, 0..99, or -1 for dashes
	 * @param seconds animation time, for the warning blink
	 */
	static byte[] render(double used, int number, double seconds)
	{
		byte[] img = new byte[Frame.PIXELS];
		int lit = litSegments(used);
		for (int i = 0; i < SEGMENTS; i++)
		{
			int y = BASE_ROW - 2 * i;
			boolean on = i < lit;
			int level = on ? LIT : GHOST;
			for (int x = Frame.WIDTH - segmentLength(i); x < Frame.WIDTH; x++)
			{
				img[Frame.index(x, y)] = (byte) level;
				if (on)
				{
					// Lit segments are solid: they also fill the gap row above them.
					img[Frame.index(x, y - 1)] = (byte) level;
				}
			}
		}
		boolean blinkOff = used >= 0.9 && (long) Math.floor(seconds * 2) % 2 == 1;
		if (number < 0)
		{
			Digits.drawDashes(img, 0, 2, 255);
		}
		else if (!blinkOff)
		{
			Digits.drawPair(img, Math.min(99, number), 0, 2, 255);
		}
		return img;
	}
}
