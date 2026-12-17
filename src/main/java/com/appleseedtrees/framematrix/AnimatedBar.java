package com.appleseedtrees.framematrix;

/**
 * A bar graph with an animation playing inside it: the bar fills from the
 * bottom to the reading, the animation keeps running in the lit part, and a
 * bright line marks the top so the level reads at a glance even where the
 * animation is dark.
 *
 * <p>Pure function of its inputs, so it can be tested and previewed.
 */
final class AnimatedBar
{
	/** Every pixel inside the bar is at least this bright, so the bar reads as solid. */
	static final int FLOOR = 28;
	/** The line along the top of the bar. */
	static final int CAP = 255;
	/** Rows kept clear above a full bar, so the cap never sits on the edge. */
	static final int HEADROOM = 1;

	private AnimatedBar()
	{
	}

	/**
	 * The glow under the animation. The helix is thin lines on black, and a glow
	 * behind it washes it out, so it plays on a dark background like the animation itself.
	 */
	static int floor(Animation animation)
	{
		return animation == Animation.HELIX ? 0 : FLOOR;
	}

	/** The bar's top as a fractional row in a panel of {@code rows} rows: rows - 1 when empty, HEADROOM when full. */
	static double top(double fill, int rows)
	{
		int h = Math.max(2, Math.min(Frame.HEIGHT, rows));
		fill = Math.max(0, Math.min(1, fill));
		return (h - 1) - (h - 1 - HEADROOM) * fill;
	}

	/**
	 * @param animation what plays inside the bar
	 * @param fill      reading, 0..1
	 * @param seconds   animation time
	 * @param side      which module, so the two sides don't play in step
	 * @param rows      panel height; rows 0 .. rows - 1 are drawn
	 */
	static byte[] render(Animation animation, double fill, double seconds, Side side, int rows)
	{
		int h = Math.max(2, Math.min(Frame.HEIGHT, rows));
		byte[] art = animation.render(seconds, side);
		int floor = floor(animation);
		byte[] img = new byte[Frame.PIXELS];
		double top = top(fill, h);
		int capRow = (int) Math.floor(top);
		// Share of the cap row that the bar covers, so it rises smoothly between rows.
		double part = 1 - (top - capRow);
		// The animation fills the panel's own height, so a short panel shows the whole picture squeezed in.
		for (int y = capRow + 1; y < h; y++)
		{
			int src = (int) Math.min(Frame.HEIGHT - 1, Math.round(y * (Frame.HEIGHT - 1) / (double) Math.max(1, h - 1)));
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				int v = Math.max(floor, art[Frame.index(x, src)] & 0xFF);
				img[Frame.index(x, y)] = (byte) v;
			}
		}
		if (capRow >= 0 && capRow < h && fill > 0)
		{
			int level = (int) Math.round(CAP * Math.max(0.35, Math.min(1, part + 0.35)));
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				img[Frame.index(x, capRow)] = (byte) level;
			}
		}
		return img;
	}
}
