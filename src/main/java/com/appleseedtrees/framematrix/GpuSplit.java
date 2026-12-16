package com.appleseedtrees.framematrix;

/**
 * Both graphics cards on one module: the discrete card grows up from the
 * middle, the integrated one grows down, so it is easy to see which one a game
 * or video is using. A small "D" sits at the top and an "I" at the bottom.
 *
 * <pre>
 *  rows  0-4   D label
 *  rows  5-15  dGPU bar, filling upward from row 15
 *  row  16     a dark gap between the two (a dotted line while the dGPU sleeps)
 *  rows 17-27  iGPU bar, filling downward from row 17
 *  rows 29-33  I label
 * </pre>
 *
 * When the discrete card is asleep its half is dark apart from a dim dotted
 * line along the middle, and its label dims, so asleep never looks like a
 * reading of 0.
 *
 * <p>Pure function of its inputs, so it can be tested and previewed.
 */
final class GpuSplit
{
	static final int BAR_ROWS = 11;
	/** The dark row between the bars; the dGPU bar ends just above it, the iGPU bar starts just below. */
	static final int MIDDLE = 16;
	static final int DGPU_LEVEL = 210;
	/** Dimmer than the dGPU, so the two halves read as two bars even when both are full. */
	static final int IGPU_LEVEL = 120;
	static final int LABEL = 120;
	static final int ASLEEP_LABEL = 40;
	static final int ASLEEP_LINE = 45;

	private GpuSplit()
	{
	}

	/**
	 * @param dgpu       discrete card load, 0..1
	 * @param dgpuAsleep true when the discrete card is powered down
	 * @param igpu       integrated card load, 0..1, or negative when there is no reading
	 */
	static byte[] render(double dgpu, boolean dgpuAsleep, double igpu)
	{
		byte[] img = new byte[Frame.PIXELS];
		Glyphs.smallLetter(img, 'D', 3, 0, dgpuAsleep ? ASLEEP_LABEL : LABEL);
		Glyphs.smallLetter(img, 'I', 3, Frame.HEIGHT - 5, igpu < 0 ? ASLEEP_LABEL : LABEL);
		if (dgpuAsleep)
		{
			for (int x = 0; x < Frame.WIDTH; x += 2)
			{
				img[Frame.index(x, MIDDLE)] = (byte) ASLEEP_LINE;
			}
		}
		else
		{
			bar(img, dgpu, MIDDLE - 1, -1, DGPU_LEVEL);
		}
		if (igpu >= 0)
		{
			bar(img, igpu, MIDDLE + 1, 1, IGPU_LEVEL);
		}
		return img;
	}

	/**
	 * Fill {@code fill * BAR_ROWS} rows from {@code start} in direction {@code step}.
	 * The last row is lit in proportion to how much of it is covered, so the bar
	 * moves smoothly rather than a whole row at a time.
	 */
	private static void bar(byte[] img, double fill, int start, int step, int level)
	{
		double rows = Math.max(0, Math.min(1, fill)) * BAR_ROWS;
		for (int i = 0; i < BAR_ROWS; i++)
		{
			double cover = Math.max(0, Math.min(1, rows - i));
			if (cover <= 0)
			{
				break;
			}
			int y = start + i * step;
			int v = (int) Math.round(level * cover);
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				img[Frame.index(x, y)] = (byte) v;
			}
		}
	}
}
