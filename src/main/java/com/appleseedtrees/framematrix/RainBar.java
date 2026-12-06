package com.appleseedtrees.framematrix;

/**
 * A reading as a tank filling with rain: the water level is the bar, its
 * surface ripples across two rows, and drops fall from the top into it. The
 * fuller the tank, the harder it rains, and each drop splashes as it lands.
 *
 * <p>Pure function of (fill, time), so it can be tested and previewed.
 */
final class RainBar
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	/** Rows of sky kept above a full tank, so drops always have room to fall. */
	static final int HEADROOM = 5;
	/** Rows per second a drop falls. */
	static final double FALL_SPEED = 26;
	static final int MAX_DROPS = 10;

	private RainBar()
	{
	}

	/** Drops in the air at a time: one in a drizzle, ten when full. */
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

		// Rain: each drop has its own rhythm and lands in a new column every fall.
		int drops = dropCount(fill);
		for (int k = 0; k < drops; k++)
		{
			double phase = FlameBar.hash(k, -7);
			double fallTime = (level + 2) / FALL_SPEED;
			double cycleLen = fallTime + 0.25 + 0.5 * FlameBar.hash(k, -8);
			double t = seconds / cycleLen + phase;
			long cycle = (long) Math.floor(t);
			int x = (int) Math.floor(FlameBar.hash(k + 101, cycle) * W);
			double elapsed = (t - cycle) * cycleLen;
			double y = elapsed * FALL_SPEED - 1;
			int ground = surface[x];
			if (y < ground - 1)
			{
				int head = (int) Math.floor(y);
				put(img, x, head, 255);
				put(img, x, head - 1, 70);
			}
			else if (elapsed < fallTime + 0.12)
			{
				// Splash: the drop hits the water and flicks up to either side.
				put(img, x - 1, ground - 1, 140);
				put(img, x + 1, ground - 1, 140);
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
