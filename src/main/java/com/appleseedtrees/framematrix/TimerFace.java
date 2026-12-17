package com.appleseedtrees.framematrix;

/**
 * Pictures for the countdown timer: water that drains from the top of the
 * module to the bottom, the time left as minutes over seconds, the three calm
 * endings, and the dim "00" that breathes afterwards.
 *
 * <p>Nothing here is brighter than {@link #MAX_LEVEL}, so the timer never
 * outshines the normal display at the same brightness setting.
 *
 * <p>Pure functions of their inputs, so they can be tested and previewed.
 */
final class TimerFace
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	static final int MAX_LEVEL = 210;
	static final int SURFACE = 200;
	static final int STILL_SURFACE = 130;
	static final int MINUTES_LEVEL = 200;
	static final int SECONDS_LEVEL = 90;
	/** The right module sits a little to the right of the left one; ripples cross the gap. */
	static final double RIGHT_OFFSET = 13;

	private TimerFace()
	{
	}

	/**
	 * Water filling {@code fill} of the module from the bottom. The surface ripples
	 * unless {@code still} (paused), and the row it crosses is lit in proportion to
	 * how much of it is under water, so it sinks smoothly, not a row at a time.
	 */
	static byte[] water(double fill, double seconds, boolean still)
	{
		return water(fill, seconds, still, 0);
	}

	private static byte[] water(double fill, double seconds, boolean still, double phase)
	{
		fill = Math.max(0, Math.min(1, fill));
		byte[] img = new byte[Frame.PIXELS];
		if (fill <= 0)
		{
			return img;
		}
		// Calm the surface as the last row drains, so the end has no splashes.
		double amp = still ? 0 : 0.45 * Math.min(1, fill * H);
		int surfaceLevel = still ? STILL_SURFACE : SURFACE;
		for (int x = 0; x < W; x++)
		{
			double wave = 0.55 * Math.sin(seconds * 2.6 + x * 0.9 + phase)
				+ 0.35 * Math.sin(seconds * 4.1 - x * 1.6 + 0.7 + phase);
			double s = (1 - fill) * H + amp * wave;
			for (int y = 0; y < H; y++)
			{
				double cover = Math.max(0, Math.min(1, y + 1 - s));
				if (cover <= 0)
				{
					continue;
				}
				double below = y - s;
				double base = below < 1.5 ? surfaceLevel : Math.max(45, 120 - 70 * below / H);
				put(img, x, y, (int) Math.round(base * cover));
			}
		}
		return img;
	}

	/** The time left: minutes on top, seconds below and dimmer. Dimmer still while paused. */
	static byte[] digits(long remainingMs, boolean paused)
	{
		byte[] img = new byte[Frame.PIXELS];
		long s = (remainingMs + 999) / 1000;
		int minutes = (int) Math.min(99, s / 60);
		int secs = (int) (s % 60);
		double dim = paused ? 0.55 : 1;
		Digits.drawPair(img, minutes, 4, 2, (int) Math.round(MINUTES_LEVEL * dim));
		Digits.drawPair(img, secs, 20, 2, (int) Math.round(SECONDS_LEVEL * dim));
		return img;
	}

	/** One frame of an ending, {@code ms} after the timer reached zero. */
	static byte[] ending(TimerEnding ending, long ms, Side side)
	{
		double t = ms / 1000.0;
		switch (ending)
		{
			case CLOUDS:
			case STARFIELD:
			case HELIX:
			case FIZZ:
				return TimerBars.ending(ending, t, side);
			case TIDE:
				return tide(t, side);
			case SWELL:
				return swell(t);
			case RIPPLES:
			default:
				return ripples(t, side);
		}
	}

	/**
	 * Ripples: a drop falls onto the left module and rings spread out across both,
	 * three times, each softer than the last.
	 */
	static byte[] ripples(double t, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		double cx = side == Side.LEFT ? 4 : 4 - RIGHT_OFFSET;
		double cy = H / 2.0;
		double[] amps = {1, 0.7, 0.45};
		for (int k = 0; k < amps.length; k++)
		{
			double tk = t - 6 * k;
			if (tk < 0)
			{
				continue;
			}
			double amp = amps[k];
			double fall = 0.8;
			if (tk < fall)
			{
				if (side == Side.LEFT)
				{
					int y = (int) Math.round(cy * tk / fall);
					put(img, 4, y, (int) Math.round(180 * amp));
					put(img, 4, y - 1, (int) Math.round(70 * amp));
				}
				continue;
			}
			double since = tk - fall;
			double r = since * 7;
			double decay = Math.exp(-since / 1.6);
			for (int x = 0; x < W; x++)
			{
				for (int y = 0; y < H; y++)
				{
					double d = Math.hypot(x - cx, y - cy);
					double ring = Math.exp(-(d - r) * (d - r));
					put(img, x, y, (int) Math.round(170 * amp * decay * ring));
				}
			}
		}
		return img;
	}

	/**
	 * Tide: water washes in to about a third with flecks of foam, draws back, comes
	 * in once more, lower, and settles.
	 */
	static byte[] tide(double t, Side side)
	{
		double h = tideHeight(t);
		byte[] img = water(h, t, false, side == Side.LEFT ? 0 : 1.3);
		if (h <= 0.02)
		{
			return img;
		}
		long frame = (long) Math.floor(t * 3);
		double surface = (1 - h) * H;
		for (int x = 0; x < W; x++)
		{
			int salt = side == Side.LEFT ? x : x + 50;
			if (FlameBar.hash(salt, frame) < 0.22)
			{
				put(img, x, (int) Math.floor(surface) - 1, 150);
			}
		}
		return img;
	}

	/** How far the tide has come in, 0..1, at {@code t} seconds into the ending. */
	static double tideHeight(double t)
	{
		double[][] keys = {{0, 0}, {5, 0.33}, {9, 0.02}, {13, 0.2}, {18, 0}};
		if (t <= 0 || t >= keys[keys.length - 1][0])
		{
			return 0;
		}
		for (int i = 1; i < keys.length; i++)
		{
			if (t <= keys[i][0])
			{
				double u = (t - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0]);
				double smooth = u * u * (3 - 2 * u);
				return keys[i - 1][1] + (keys[i][1] - keys[i - 1][1]) * smooth;
			}
		}
		return 0;
	}

	/** Swell: a soft band of light rolls up both modules and back down, three times. */
	static byte[] swell(double t)
	{
		byte[] img = new byte[Frame.PIXELS];
		int cycle = (int) Math.floor(t / 6);
		if (t < 0 || cycle > 2)
		{
			return img;
		}
		double amp = new double[]{1, 0.8, 0.6}[cycle];
		double centre = H / 2.0 + (H / 2.0 + 4) * Math.cos(2 * Math.PI * t / 6);
		for (int x = 0; x < W; x++)
		{
			double c = centre + 0.6 * Math.sin(x * 0.8 + t);
			for (int y = 0; y < H; y++)
			{
				double d = y - c;
				put(img, x, y, (int) Math.round(160 * amp * Math.exp(-d * d / 18)));
			}
		}
		return img;
	}

	/**
	 * After the ending: a dim "00" breathes on the digits side and a still, dim line
	 * of water lies along the bottom of the other, until the timer is dismissed.
	 */
	static byte[] done(long msSinceDone, boolean digitsSide)
	{
		byte[] img = new byte[Frame.PIXELS];
		double breath = 0.5 - 0.5 * Math.cos(2 * Math.PI * (msSinceDone / 4000.0));
		int level = (int) Math.round(35 + 40 * breath);
		if (digitsSide)
		{
			Digits.drawPair(img, 0, 12, 2, level);
		}
		else
		{
			for (int x = 0; x < W; x++)
			{
				put(img, x, H - 1, level);
			}
		}
		return img;
	}

	/** Cross-fade: {@code k} = 0 gives {@code from}, 1 gives {@code to}. Null is a dark module. */
	static byte[] blend(byte[] from, byte[] to, double k)
	{
		byte[] out = new byte[Frame.PIXELS];
		k = Math.max(0, Math.min(1, k));
		for (int i = 0; i < out.length; i++)
		{
			int a = from == null ? 0 : from[i] & 0xFF;
			int b = to == null ? 0 : to[i] & 0xFF;
			out[i] = (byte) Math.round(a + (b - a) * k);
		}
		return out;
	}

	private static void put(byte[] img, int x, int y, int level)
	{
		if (x < 0 || x >= W || y < 0 || y >= H || level <= 0)
		{
			return;
		}
		int i = Frame.index(x, y);
		img[i] = (byte) Math.min(MAX_LEVEL, Math.max(img[i] & 0xFF, level));
	}
}
