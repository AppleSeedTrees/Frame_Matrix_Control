package com.appleseedtrees.framematrix;

/**
 * Slow, dim animations for a locked screen. Each is a pure function of time and
 * side, so the two modules move together but not identically.
 */
final class LockScene
{
	/** The brightest any lock animation gets, so a dark room stays dark. */
	static final int MAX = 150;
	/** One breath, in seconds. */
	static final double BREATH_S = 6.0;

	private LockScene()
	{
	}

	static byte[] render(LockAction action, double seconds, Side side)
	{
		switch (action)
		{
			case BREATHING:
				return breathing(seconds, side);
			case WAVES:
				return waves(seconds, side);
			case FRACTAL:
				return fractal(seconds, side);
			default:
				return new byte[Frame.PIXELS];
		}
	}

	/**
	 * A soft glow that swells from the middle of the module and fades, like slow
	 * breathing. The right module breathes a moment after the left.
	 */
	static byte[] breathing(double seconds, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		double phase = (seconds + (side == Side.RIGHT ? 0.6 : 0)) / BREATH_S * 2 * Math.PI;
		// 0 = out, 1 = in; eased so it lingers at both ends.
		double breath = 0.5 - 0.5 * Math.cos(phase);
		double reach = 4 + 13 * breath;
		double cx = (Frame.WIDTH - 1) / 2.0;
		double cy = (Frame.HEIGHT - 1) / 2.0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				double d = Math.hypot((x - cx) * 2.2, y - cy);
				double v = Math.max(0, 1 - d / reach);
				int level = (int) Math.round(MAX * v * v * (0.35 + 0.65 * breath));
				img[Frame.index(x, y)] = (byte) level;
			}
		}
		return img;
	}

	/** Gentle swells rolling up the modules, crossing at a slight angle. */
	static byte[] waves(double seconds, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		double offset = side == Side.RIGHT ? 3.1 : 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				double a = Math.sin(y * 0.45 + seconds * 0.9 + x * 0.25 + offset);
				double b = Math.sin(y * 0.21 - seconds * 0.4 - x * 0.35 + offset * 0.5);
				double v = (a + 0.6 * b + 1.6) / 3.2;
				v = Math.max(0, Math.min(1, v));
				img[Frame.index(x, y)] = (byte) Math.round(MAX * Math.pow(v, 2.5));
			}
		}
		return img;
	}

	/**
	 * A Julia set whose constant circles slowly, so its curls grow, fold and
	 * drift over a minute or so. The two modules show the top and bottom of one
	 * picture.
	 */
	static byte[] fractal(double seconds, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		final int maxIter = 48;
		// c walks just inside the edge of the Mandelbrot set's main cardioid,
		// so the picture is always one connected shape with a filled middle.
		double angle = seconds * 0.05;
		double cr = 0.97 * (Math.cos(angle) / 2 - Math.cos(2 * angle) / 4);
		double ci = 0.97 * (Math.sin(angle) / 2 - Math.sin(2 * angle) / 4);
		double yShift = side == Side.LEFT ? -0.95 : 0.95;
		double[] smooth = new double[Frame.PIXELS];
		double low = Double.MAX_VALUE;
		double high = 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				double zr = (x - (Frame.WIDTH - 1) / 2.0) * 0.16;
				double zi = (y - (Frame.HEIGHT - 1) / 2.0) * 0.058 + yShift;
				int i = 0;
				while (i < maxIter && zr * zr + zi * zi < 4)
				{
					double t = zr * zr - zi * zi + cr;
					zi = 2 * zr * zi + ci;
					zr = t;
					i++;
				}
				int k = Frame.index(x, y);
				if (i >= maxIter)
				{
					smooth[k] = -1;
					continue;
				}
				double v = i + 1 - Math.log(Math.log(Math.sqrt(zr * zr + zi * zi)) / Math.log(2)) / Math.log(2);
				smooth[k] = Math.max(0, v);
				low = Math.min(low, smooth[k]);
				high = Math.max(high, smooth[k]);
			}
		}
		// Stretch what this frame shows over the whole dim range, so the
		// bands stand apart; points inside the set get a faint fill.
		double span = Math.max(1, high - low);
		for (int k = 0; k < Frame.PIXELS; k++)
		{
			if (smooth[k] < 0)
			{
				img[k] = (byte) 12;
				continue;
			}
			double v = Math.sqrt((smooth[k] - low) / span);
			img[k] = (byte) Math.round(MAX * v);
		}
		return img;
	}
}
