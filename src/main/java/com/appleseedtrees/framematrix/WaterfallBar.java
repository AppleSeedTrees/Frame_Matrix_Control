package com.appleseedtrees.framematrix;

/**
 * A reading's recent history, one row per second: the newest row is at the
 * top and older rows sit below it, dimmer the older they are. In each row
 * the value is how far a line reaches across from the left, with a brighter
 * pixel at its tip, so a spike stays in view as it falls down the panel.
 *
 * <p>Pure function of its inputs, so it can be tested and previewed.
 */
final class WaterfallBar
{
	private static final int W = Frame.WIDTH;
	/** Tip of the newest row. */
	static final int NEWEST = 230;
	/** Tip of the oldest row on a full-height panel. */
	static final int OLDEST = 30;
	/** The line behind the tip, as a share of the tip's level. */
	static final double BODY = 0.45;
	/** A second with no reading: one dim dot in the middle. */
	static final int GAP = 12;

	private WaterfallBar()
	{
	}

	/**
	 * @param live    the current value, 0..1, for the top row, so it moves smoothly
	 *                between samples; negative when there is no reading
	 * @param history older samples, newest first, {@code NaN} where there was no reading
	 * @param rows    panel height; rows 0 .. rows - 1 are drawn
	 */
	static byte[] render(double live, double[] history, int rows)
	{
		byte[] img = new byte[Frame.PIXELS];
		rows = Math.max(1, Math.min(Frame.HEIGHT, rows));
		for (int age = 0; age < rows; age++)
		{
			// Newest at the top, flowing down like water.
			int y = age;
			double value = age == 0 ? (live < 0 ? Double.NaN : live)
				: age - 1 < history.length ? history[age - 1] : Double.NaN;
			// Fade evenly from the newest row to the oldest one on a full module.
			double t = age / (double) (Frame.HEIGHT - 1);
			int tip = (int) Math.round(NEWEST - (NEWEST - OLDEST) * t);
			row(img, y, value, tip);
		}
		return img;
	}

	private static void row(byte[] img, int y, double value, int tip)
	{
		if (Double.isNaN(value))
		{
			img[Frame.index(W / 2, y)] = (byte) GAP;
			return;
		}
		double reach = Math.max(0, Math.min(1, value)) * W;
		if (reach <= 0)
		{
			// Zero still shows: a dim tip in the first column.
			img[Frame.index(0, y)] = (byte) Math.max(1, tip / 4);
			return;
		}
		int full = (int) Math.floor(reach);
		double part = reach - full;
		int body = Math.max(1, (int) Math.round(tip * BODY));
		for (int x = 0; x < Math.min(full, W); x++)
		{
			img[Frame.index(x, y)] = (byte) body;
		}
		// The tip: the last whole column, or the partly covered one past it.
		if (part > 0.25 && full < W)
		{
			img[Frame.index(full, y)] = (byte) Math.max(1, (int) Math.round(tip * (0.4 + 0.6 * part)));
		}
		else if (full > 0)
		{
			img[Frame.index(full - 1, y)] = (byte) tip;
		}
	}
}
