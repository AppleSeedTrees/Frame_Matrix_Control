package com.appleseedtrees.framematrix;

/**
 * A reading as a tank filling with rain: the water level is the bar, its
 * surface ripples across two rows, and rain falls into it as whole-column
 * streaks. The fuller the tank, the more columns rain at once.
 *
 * <p>Pure function of (fill, time), so it can be tested and previewed.
 */
final class RainBar
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	/** Rows of sky kept above a full tank, so drops always have room to fall. */
	static final int HEADROOM = 5;
	/** About how long one streak of rain lasts before it moves to another column. */
	static final double STREAK_SECONDS = 0.9;
	/** Brightest a streak gets, kept below the water's surface. */
	static final int STREAK_PEAK = 200;
	/** At most six of the nine columns rain at once, so the water stays readable. */
	static final int MAX_DROPS = 6;

	private RainBar()
	{
	}

	/** Columns raining at a time: one in a drizzle, six when full. */
	static int dropCount(double fill)
	{
		return 1 + (int) Math.round(Math.max(0, Math.min(1, fill)) * (MAX_DROPS - 1));
	}

	static byte[] render(double fill, double seconds)
	{
		fill = Math.max(0, Math.min(1, fill));
		byte[] img = new byte[Frame.PIXELS];
		double level = HEADROOM + (H - HEADROOM - 1) * (1 - fill);

		// Water: the surface rides a slow swell across the columns, two rows deep.
		int[] surface = new int[W];
		for (int x = 0; x < W; x++)
		{
			double wave = 0.55 * Math.sin(seconds * 2.6 + x * 0.9) + 0.35 * Math.sin(seconds * 4.1 - x * 1.6 + 0.7);
			int s = (int) Math.round(level + wave);
			s = Math.max(0, Math.min(H - 1, s));
			surface[x] = s;
			img[Frame.index(x, s)] = (byte) 235;
			if (s + 1 < H)
			{
				img[Frame.index(x, s + 1)] = (byte) 165;
			}
			for (int y = s + 2; y < H; y++)
			{
				double depth = (y - s) / (double) Math.max(1, H - s);
				img[Frame.index(x, y)] = (byte) Math.round(110 - 60 * depth);
			}
		}

		// Rain: each streak lights a whole column from the top down to the water,
		// flashes in, fades out and moves to a new column. Whole columns read well
		// on the modules, where a single falling dot looks jerky.
		int streaks = dropCount(fill);
		boolean[] taken = new boolean[W];
		for (int k = 0; k < streaks; k++)
		{
			double cycleLen = STREAK_SECONDS * (0.8 + 0.6 * FlameBar.hash(k, -8));
			double t = seconds / cycleLen + FlameBar.hash(k, -7);
			long cycle = (long) Math.floor(t);
			double u = t - cycle;
			int x = (int) Math.floor(FlameBar.hash(k + 101, cycle) * W);
			// Two streaks never share a column, so the sky never fills a whole row.
			for (int tries = 0; taken[x] && tries < W; tries++)
			{
				x = (x + 1) % W;
			}
			taken[x] = true;
			double glow = u < 0.1 ? u / 0.1 : u < 0.6 ? 1 : (1 - u) / 0.4;
			int ground = surface[x];
			for (int y = 0; y < ground; y++)
			{
				// Faint at the top, brighter where it meets the water.
				double shade = 0.3 + 0.7 * y / (double) Math.max(1, ground);
				put(img, x, y, (int) Math.round(STREAK_PEAK * shade * glow));
			}
			if (glow > 0.5)
			{
				put(img, x, ground, 255);
			}
		}
		return img;
	}

	private static void put(byte[] img, int x, int y, int level)
	{
		if (x < 0 || x >= W || y < 0 || y >= H)
		{
			return;
		}
		int i = Frame.index(x, y);
		img[i] = (byte) Math.max(img[i] & 0xFF, level);
	}
}
