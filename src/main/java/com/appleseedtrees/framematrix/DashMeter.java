package com.appleseedtrees.framematrix;

/**
 * Memory use in the style of a 90s car's digital dashboard: a two-digit
 * percentage at the top, and under it a stack of segments, each flush to the
 * right edge and longer than the one below, so the lit segments form a solid
 * wedge that widens to the left as it climbs. Unlit segments are thin and glow
 * faintly, like an LCD's unpowered segments. Above 90 % the readout blinks, for readings where that is a warning.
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
		return render(used, number, seconds, true);
	}

	/** @param blink whether the readout blinks above 90 % (only where a high reading is a warning) */
	static byte[] render(double used, int number, double seconds, boolean blink)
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
		boolean blinkOff = blink && used >= 0.9 && (long) Math.floor(seconds * 2) % 2 == 1;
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

	/**
	 * A short dashboard for a half-height panel: the two digits at normal size on
	 * top, and under them one-row segments that widen as they climb.
	 *
	 * @param rows panel height, at least 9
	 */
	static byte[] renderShort(double used, int number, double seconds, int rows)
	{
		return renderShort(used, number, seconds, rows, true);
	}

	/** @param blink whether the readout blinks above 90 % */
	static byte[] renderShort(double used, int number, double seconds, int rows, boolean blink)
	{
		byte[] img = new byte[Frame.PIXELS];
		int segments = Math.max(2, rows - Digits.HEIGHT - 1);
		int lit = (int) Math.round(Math.max(0, Math.min(1, used)) * segments);
		for (int i = 0; i < segments; i++)
		{
			int y = rows - 1 - i;
			int length = 1 + (int) Math.round(i * (Frame.WIDTH - 1) / (double) (segments - 1));
			int level = i < lit ? LIT : GHOST;
			for (int x = Frame.WIDTH - length; x < Frame.WIDTH; x++)
			{
				img[Frame.index(x, y)] = (byte) level;
			}
		}
		boolean blinkOff = blink && used >= 0.9 && (long) Math.floor(seconds * 2) % 2 == 1;
		if (number < 0)
		{
			Digits.drawDashes(img, 0, 1, 255);
		}
		else if (!blinkOff)
		{
			Digits.drawPair(img, Math.min(99, number), 0, 1, 255);
		}
		return img;
	}

	/** Lit level of the segment that marks a recent peak: well above an unlit segment, well below a lit one. */
	static final int PEAK = 70;

	/**
	 * Mark the highest segment of a recent peak on a dashboard drawn by
	 * {@link #render} (when {@code rows} is the full height) or by
	 * {@link #renderShort}, if that segment isn't lit already.
	 */
	static void markPeak(byte[] img, double peak, int rows)
	{
		boolean full = rows >= Frame.HEIGHT;
		int segments = full ? SEGMENTS : Math.max(2, rows - Digits.HEIGHT - 1);
		int i = (int) Math.round(Math.max(0, Math.min(1, peak)) * segments) - 1;
		if (i < 0)
		{
			return;
		}
		int y = full ? BASE_ROW - 2 * i : rows - 1 - i;
		int length = full ? segmentLength(i) : 1 + (int) Math.round(i * (Frame.WIDTH - 1) / (double) (segments - 1));
		for (int x = Frame.WIDTH - length; x < Frame.WIDTH; x++)
		{
			int k = Frame.index(x, y);
			if ((img[k] & 0xFF) < PEAK)
			{
				img[k] = (byte) PEAK;
			}
		}
	}
}
