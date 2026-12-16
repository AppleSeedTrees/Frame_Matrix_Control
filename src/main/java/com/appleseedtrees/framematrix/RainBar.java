package com.appleseedtrees.framematrix;

/**
 * A reading as a tank filling with rain: the water level is the bar, its
 * surface ripples across two rows, and drops fall into it one row per display
 * update and splash as they land. The fuller the tank, the more drops fall.
 *
 * <p>Pure function of (fill, time), so it can be tested and previewed.
 */
final class RainBar
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	/** Rows of sky kept above a full tank, so drops always have room to fall. */
	static final int HEADROOM = 5;
	/** A falling drop: a bright head and the one dimmer pixel above it. */
	static final int HEAD = 255;
	static final int TRAIL = 70;
	static final int MAX_DROPS = 8;

	private RainBar()
	{
	}

	/** The water's resting surface for a fill, as a fractional row in a panel of {@code rows} rows. */
	static double level(double fill, int rows)
	{
		int h = Math.max(4, Math.min(H, rows));
		int headroom = h == H ? HEADROOM : Math.max(2, (int) Math.round(HEADROOM * h / (double) H));
		fill = Math.max(0, Math.min(1, fill));
		return headroom + (h - headroom - 1) * (1 - fill);
	}

	/** Drops falling at a time: one in a drizzle, eight when full. */
	static int dropCount(double fill)
	{
		return 1 + (int) Math.round(Math.max(0, Math.min(1, fill)) * (MAX_DROPS - 1));
	}

	static byte[] render(double fill, double seconds)
	{
		return render(fill, seconds, H);
	}

	/**
	 * Rain in rows {@code 0 .. rows - 1} only, for half-height panels; the sky
	 * above the tank shrinks with the panel.
	 */
	static byte[] render(double fill, double seconds, int rows)
	{
		final int H = Math.max(4, Math.min(RainBar.H, rows));
		fill = Math.max(0, Math.min(1, fill));
		byte[] img = new byte[Frame.PIXELS];
		double level = level(fill, H);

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

		// Rain: each drop is a bright head with one dim pixel trailing it, and it
		// moves exactly one row per display update, so the modules show every step.
		long tick = (long) Math.floor(seconds * 1000.0 / Compositor.TICK_MS + 1e-6);
		int drops = dropCount(fill);
		for (int k = 0; k < drops; k++)
		{
			// A fall lasts as many updates as there are rows above the water, then a
			// short pause of the drop's own; so a full tank, with a short fall, rains
			// more often.
			int period = (int) Math.round(level) + 2 + (int) Math.floor(FlameBar.hash(k, -8) * 6);
			long t = tick + (long) Math.floor(FlameBar.hash(k, -7) * period);
			long cycle = Math.floorDiv(t, period);
			int row = (int) Math.floorMod(t, period);
			int x = (int) Math.floor(FlameBar.hash(k + 101, cycle) * W);
			int ground = surface[x];
			if (row < ground)
			{
				put(img, x, row, HEAD, H);
				put(img, x, row - 1, TRAIL, H);
			}
			else if (row == ground)
			{
				// Splash: the drop hits the water and flicks up to either side.
				put(img, x - 1, ground - 1, 140, H);
				put(img, x + 1, ground - 1, 140, H);
				put(img, x, ground, 255, H);
			}
		}
		return img;
	}

	private static void put(byte[] img, int x, int y, int level, int rows)
	{
		if (x < 0 || x >= W || y < 0 || y >= rows)
		{
			return;
		}
		int i = Frame.index(x, y);
		img[i] = (byte) Math.max(img[i] & 0xFF, level);
	}
}
