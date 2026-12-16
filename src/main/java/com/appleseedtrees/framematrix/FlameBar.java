package com.appleseedtrees.framematrix;

/**
 * CPU use as a bar that fills from the bottom. Its top burns: each column
 * carries a flickering flame whose height grows with the load, so a busy CPU
 * licks the top of the module and throws the odd spark.
 *
 * <p>Pure function of (load, time), so it can be tested and previewed.
 */
final class FlameBar
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	/** Rows kept above a full bar for the flames. */
	static final int HEADROOM = 8;

	private FlameBar()
	{
	}

	/**
	 * @param load    0..1
	 * @param seconds animation time
	 */
	static byte[] render(double load, double seconds)
	{
		byte[] img = new byte[Frame.PIXELS];
		renderInto(img, 0, W, load, seconds, false);
		return img;
	}

	/**
	 * Draw a flame bar into columns {@code x0 .. x0 + width - 1} of {@code img}.
	 *
	 * @param softEdges dim the bar's outer columns a little, so bars drawn side by
	 *                  side in the compact view stay apart
	 */
	static void renderInto(byte[] img, int x0, int width, double load, double seconds, boolean softEdges)
	{
		renderInto(img, x0, width, H, load, seconds, softEdges);
	}

	/** A flame bar of full module width in rows {@code 0 .. rows - 1}, for half-height panels. */
	static byte[] render(double load, double seconds, int rows)
	{
		byte[] img = new byte[Frame.PIXELS];
		renderInto(img, 0, W, rows, load, seconds, false);
		return img;
	}

	/**
	 * Draw a flame bar into columns {@code x0 .. x0 + width - 1} and rows
	 * {@code 0 .. rows - 1}. A shorter panel keeps the same look, with the headroom
	 * and the flames scaled to its height.
	 */
	static void renderInto(byte[] img, int x0, int width, int rows, double load, double seconds, boolean softEdges)
	{
		final int H = Math.max(1, Math.min(FlameBar.H, rows));
		double scale = H / (double) FlameBar.H;
		load = Math.max(0, Math.min(1, load));
		int x1 = x0 + width;
		// The bar tops out a few rows below the edge, so the flames always have room to burn.
		double top = top(load, H);
		int firstBody = (int) Math.ceil(top);

		// The bar: dim embers at the bottom, warmer toward the flames. The row the
		// top passes through is lit by the part of it that the bar covers, so the
		// bar glides instead of stepping a whole row.
		for (int y = Math.max(0, firstBody - 1); y < H; y++)
		{
			double cover = Math.min(1.0, y + 1 - top);
			if (cover <= 0)
			{
				continue;
			}
			double depth = Math.max(0, (y - top) / Math.max(1.0, H - top));
			int level = (int) Math.round((150 - 90 * depth) * cover);
			for (int x = x0; x < x1; x++)
			{
				boolean edge = softEdges && width > 2 && (x == x0 || x == x1 - 1);
				img[Frame.index(x, y)] = (byte) (edge ? level * 3 / 5 : level);
			}
		}

		// Flames: one tongue per column, each with its own rhythm, taller and wilder as the load climbs.
		// Shorter panels keep taller flames than a straight scale-down, so they still read as flames.
		double amp = (2.5 + 6.5 * load * load) * Math.pow(scale, 0.6);
		long frame = (long) Math.floor(seconds * 12);
		for (int x = x0; x < x1; x++)
		{
			double phase = hash(x, -1) * 6.283;
			double n = 0.5
				+ 0.35 * Math.sin(seconds * (6.0 + 3.0 * hash(x, -2)) + phase)
				+ 0.15 * Math.sin(seconds * 13.7 - x * 2.3 + phase)
				+ 0.2 * (hash(x, frame) - 0.5) * 2;
			double flame = amp * Math.max(0.3, Math.min(1.4, n + 0.35));
			// The tongue covers [top - flame, top); each row is lit by how much of it the tongue covers.
			for (int y = (int) Math.floor(top - flame); y < firstBody; y++)
			{
				if (y < 0)
				{
					continue;
				}
				double cover = Math.min(y + 1, top) - Math.max(y, top - flame);
				if (cover <= 0)
				{
					continue;
				}
				double fromBase = top - (y + 0.5);
				double fade = Math.max(0, Math.min(1, 1.0 - fromBase / flame));
				int level = (int) Math.round((25 + 230 * fade) * cover);
				int i = Frame.index(x, y);
				// The row the top passes through holds both the bar and the tongue's base.
				int below = img[i] & 0xFF;
				int sum = y == firstBody - 1 ? below + level : Math.max(below, level);
				img[i] = (byte) Math.min(255, sum);
			}
		}

		// Sparks above the flames when the CPU is very busy.
		if (load > 0.8)
		{
			for (int x = x0; x < x1; x++)
			{
				if (hash(x + 31, frame) > 0.9)
				{
					int y = (int) Math.floor(hash(x + 77, frame) * Math.max(1, top - amp));
					if (y >= 0 && y < H && img[Frame.index(x, y)] == 0)
					{
						img[Frame.index(x, y)] = (byte) 120;
					}
				}
			}
		}
	}

	/**
	 * Where a bar of this load tops out, as a fractional row in a panel of
	 * {@code rows} rows. The peak line uses it too.
	 */
	static double top(double load, int rows)
	{
		int h = Math.max(1, Math.min(H, rows));
		int headroom = h == H ? HEADROOM : Math.max(3, (int) Math.round(HEADROOM * h / (double) H));
		load = Math.max(0, Math.min(1, load));
		return headroom + (h - headroom) * (1 - load);
	}

	/** Repeatable pseudo-random value in 0..1 for a column and animation frame. */
	static double hash(int x, long frame)
	{
		long h = x * 0x9E3779B97F4A7C15L + frame * 0xC2B2AE3D27D4EB4FL;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		return (h >>> 11) / (double) (1L << 53);
	}
}
