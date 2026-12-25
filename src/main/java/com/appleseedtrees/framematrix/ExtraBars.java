package com.appleseedtrees.framematrix;

/**
 * Five drawn bar styles: Soda fizz, Lightning, Equalizer, Starfield and Vine.
 * Each is a bar that rises and falls with the reading, with something alive
 * inside it. Like the animated bars, the bar's top is
 * {@link AnimatedBar#top(double, int)}, so the peak line lines up the same way.
 *
 * <p>Pure function of its inputs: every random choice comes from
 * {@link Animations#hash}, keyed on the time slot and the side, so the two
 * modules differ and a frame can be drawn again exactly.
 */
final class ExtraBars
{
	/** The faint glow inside every bar, so the bar reads as solid. */
	static final int FLOOR = AnimatedBar.FLOOR;

	private ExtraBars()
	{
	}

	/** Whether this class draws the style. */
	static boolean draws(Style style)
	{
		switch (style)
		{
			case FIZZ:
			case LIGHTNING:
			case EQUALIZER:
			case STARFIELD:
			case VINE:
				return true;
			default:
				return false;
		}
	}

	/**
	 * @param style   one of the styles {@link #draws(Style)} accepts
	 * @param fill    reading, 0..1
	 * @param seconds animation time
	 * @param side    which module, so the two sides don't play in step
	 * @param rows    panel height; rows 0 .. rows - 1 are drawn
	 */
	static byte[] render(Style style, double fill, double seconds, Side side, int rows)
	{
		int h = Math.max(2, Math.min(Frame.HEIGHT, rows));
		fill = Math.max(0, Math.min(1, fill));
		int seed = side == Side.RIGHT ? 7919 : 31;
		switch (style)
		{
			case FIZZ:
				return fizz(fill, seconds, seed, h);
			case LIGHTNING:
				return lightning(fill, seconds, seed, h);
			case EQUALIZER:
				return equalizer(fill, seconds, seed, h);
			case STARFIELD:
				return starfield(fill, seconds, seed, h);
			case VINE:
				return vine(fill, seconds, seed, h);
			default:
				throw new IllegalArgumentException("Not a drawn bar: " + style);
		}
	}

	private static void set(byte[] img, int x, int y, int h, int level)
	{
		if (x < 0 || x >= Frame.WIDTH || y < 0 || y >= h)
		{
			return;
		}
		int i = Frame.index(x, y);
		if ((img[i] & 0xFF) < level)
		{
			img[i] = (byte) Math.min(255, level);
		}
	}

	/** The faint body under the cap; returns the cap row, or h when the bar is empty. */
	private static int body(byte[] img, double fill, int h, int level)
	{
		if (fill <= 0)
		{
			return h;
		}
		int cap = (int) Math.floor(AnimatedBar.top(fill, h));
		for (int y = cap; y < h; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				set(img, x, y, h, level);
			}
		}
		return cap;
	}

	/** How lit the cap row is: more as the bar covers more of it, so it glides between rows. */
	private static int capLevel(double fill, int h, int full)
	{
		double top = AnimatedBar.top(fill, h);
		double part = 1 - (top - Math.floor(top));
		return (int) Math.round(full * Math.max(0.35, Math.min(1, part + 0.35)));
	}

	private static void capLine(byte[] img, double fill, int cap, int h, int level)
	{
		if (cap >= h)
		{
			return;
		}
		int v = capLevel(fill, h, level);
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			set(img, x, cap, h, v);
		}
	}

	/** Bubbles rise through the drink and pop at the surface. The fuller it is, the more it fizzes. */
	static byte[] fizz(double fill, double seconds, int seed, int h)
	{
		return fizz(fill, seconds, seed, h, 2 + (int) Math.round(fill * 12));
	}

	/** Soda fizz with {@code bubbles} bubbles rising at once. */
	static byte[] fizz(double fill, double seconds, int seed, int h, int bubbles)
	{
		byte[] img = new byte[Frame.PIXELS];
		int cap = body(img, fill, h, 40);
		if (cap >= h)
		{
			return img;
		}
		// A foamy surface: mostly bright, with a few pixels flickering.
		long slot = (long) Math.floor(seconds * 6);
		int base = capLevel(fill, h, 200);
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			double flicker = Animations.hash(seed + x, (int) slot, 3);
			set(img, x, cap, h, flicker < 0.25 ? base / 2 : base);
		}
		int depth = h - 1 - cap;
		if (depth < 1)
		{
			return img;
		}
		for (int b = 0; b < bubbles; b++)
		{
			double speed = 5 + 5 * Animations.hash(seed, b, 11);
			double phase = Animations.hash(seed, b, 12);
			double travel = seconds * speed / (depth + 1) + phase;
			long lap = (long) Math.floor(travel);
			double along = travel - lap;
			// Each lap starts in a new column.
			int x = (int) (Animations.hash(seed + b, (int) lap, 13) * Frame.WIDTH);
			int y = h - 1 - (int) Math.floor(along * (depth + 1));
			// A little wobble as it rises.
			x += (y % 4 == 0) ? 1 : (y % 4 == 2 ? -1 : 0);
			x = Math.max(0, Math.min(Frame.WIDTH - 1, x));
			if (y > cap)
			{
				set(img, x, y, h, 230);
				set(img, x, y + 1, h, 90);
			}
			else
			{
				// Popping at the surface: a spark on the foam and a dot just above it.
				set(img, x, cap, h, 255);
				set(img, x, cap - 1, h, 110);
			}
		}
		return img;
	}

	/** A jagged bolt crackles up from the bottom to the bar's top, forking more as the reading climbs. */
	static byte[] lightning(double fill, double seconds, int seed, int h)
	{
		byte[] img = new byte[Frame.PIXELS];
		final double strikesPerSecond = 5;
		long strike = (long) Math.floor(seconds * strikesPerSecond);
		double age = seconds * strikesPerSecond - strike;
		// The whole bar glows a moment after each strike.
		int glow = FLOOR + (int) Math.round(40 * Math.max(0, 1 - age * 4));
		int cap = body(img, fill, h, glow);
		if (cap >= h)
		{
			return img;
		}
		capLine(img, fill, cap, h, 255);
		int bright = (int) Math.round(255 * (1 - 0.55 * age));
		int key = (int) strike;
		int x = 3 + (int) (Animations.hash(seed, key, 21) * 3);
		int forks = (int) Math.floor(fill * 4);
		for (int y = h - 1; y > cap; y--)
		{
			set(img, x, y, h, bright);
			double turn = Animations.hash(seed + y, key, 22);
			int step = turn < 0.33 ? -1 : turn < 0.66 ? 0 : 1;
			if (step != 0)
			{
				// A diagonal step keeps the bolt joined up.
				set(img, x + step, y, h, bright);
			}
			x = Math.max(0, Math.min(Frame.WIDTH - 1, x + step));
			if (forks > 0 && y < h - 2 && Animations.hash(seed + y, key, 23) < 0.18)
			{
				forks--;
				int dir = Animations.hash(seed + y, key, 24) < 0.5 ? -1 : 1;
				int length = 2 + (int) (Animations.hash(seed + y, key, 25) * 4);
				int fx = x;
				for (int i = 1; i <= length; i++)
				{
					fx += dir;
					if (y - i > cap)
					{
						set(img, fx, y - i, h, bright * 3 / 5);
					}
				}
			}
		}
		return img;
	}

	/** How high column x of the equalizer reaches at time t, 0..1, so that the nine columns average to the reading. */
	static double[] columns(double fill, double t, int seed)
	{
		double[] wave = new double[Frame.WIDTH];
		double mean = 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			double f1 = 2.0 + 4.0 * Animations.hash(seed, x, 31);
			double f2 = 5.0 + 6.0 * Animations.hash(seed, x, 32);
			double p = 6.283 * Animations.hash(seed, x, 33);
			wave[x] = 0.65 * Math.sin(t * f1 + p) + 0.35 * Math.sin(t * f2 + 2 * p);
			mean += wave[x];
		}
		mean /= Frame.WIDTH;
		// Waves differ from their mean by at most 2, so this keeps every column inside 0..1
		// and the average exactly on the reading.
		double swing = 0.45 * Math.min(fill, 1 - fill);
		double[] col = new double[Frame.WIDTH];
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			col[x] = fill <= 0 ? 0 : Math.max(0, Math.min(1, fill + swing * (wave[x] - mean)));
		}
		return col;
	}

	/** Nine columns bounce around the reading like a stereo's meter, each with a peak dot that falls back. */
	static byte[] equalizer(double fill, double seconds, int seed, int h)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (fill <= 0)
		{
			return img;
		}
		double[] now = columns(fill, seconds, seed);
		// Peak dots: the highest each column reached in the last second, a little lower the older it is.
		double[] peak = now.clone();
		for (int k = 1; k <= 10; k++)
		{
			double[] then = columns(fill, seconds - k * 0.1, seed);
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				peak[x] = Math.max(peak[x], then[x] - k * 0.012);
			}
		}
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			int top = (int) Math.floor(AnimatedBar.top(now[x], h));
			for (int y = top; y < h; y++)
			{
				set(img, x, y, h, y == top ? 255 : 120);
			}
			int dot = (int) Math.floor(AnimatedBar.top(peak[x], h));
			if (dot < top - 1)
			{
				set(img, x, dot, h, 150);
			}
		}
		// A dim mark across at the reading itself, so the level reads between the bouncing columns.
		int cap = (int) Math.floor(AnimatedBar.top(fill, h));
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			set(img, x, cap, h, 55);
		}
		return img;
	}

	/** How many stars a full module holds. */
	static final int STARS = 26;
	/** Seconds a star takes to fade in, and to fade out. */
	static final double STAR_FADE = 4;

	/** How long star i lives before it fades out and a new one appears somewhere else. */
	static double starLife(int i, int seed)
	{
		return 40 + 40 * Animations.hash(seed, i, 47);
	}

	/**
	 * Star i at time t: {x, y, level}. Each star stays put for its life, shimmering
	 * slowly brighter and dimmer, then fades out while its next one fades in elsewhere.
	 */
	static int[] star(int i, double t, int seed, int h)
	{
		double life = starLife(i, seed);
		double age = t + life * Animations.hash(seed, i, 48);
		long generation = (long) Math.floor(age / life);
		double into = age - generation * life;
		int key = i * 7919 + (int) generation;
		int x = (int) (Animations.hash(seed, key, 41) * Frame.WIDTH);
		int y = (int) (Animations.hash(seed, key, 42) * h);
		// A slow shimmer: a full swing takes 5 to 11 seconds.
		double rate = 6.283 / (5 + 6 * Animations.hash(seed, key, 43));
		double phase = 6.283 * Animations.hash(seed, key, 44);
		double shimmer = 0.5 + 0.5 * Math.sin(t * rate + phase);
		double fade = Math.min(1, Math.min(into, life - into) / STAR_FADE);
		int level = (int) Math.round((50 + 205 * shimmer) * Math.max(0, fade));
		return new int[] {x, y, level};
	}

	/** Still stars shimmer in the dark inside the bar, one now and then fading out as a new one appears, with a rare shooting star. */
	static byte[] starfield(double fill, double seconds, int seed, int h)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (fill <= 0)
		{
			return img;
		}
		int cap = (int) Math.floor(AnimatedBar.top(fill, h));
		capLine(img, fill, cap, h, 230);
		sky(img, cap, seconds, seed, h);
		return img;
	}

	/**
	 * The night sky below row {@code cap}: still stars that shimmer and are now
	 * and then replaced, with a rare shooting star. The Starfield bar and the
	 * Starfield animation both draw it, so they look the same.
	 *
	 * @param cap rows at or above this one stay dark; -1 for the whole module
	 */
	static void sky(byte[] img, int cap, double seconds, int seed, int h)
	{
		for (int i = 0; i < STARS; i++)
		{
			int[] s = star(i, seconds, seed, h);
			if (s[1] > cap)
			{
				set(img, s[0], s[1], h, s[2]);
			}
		}
		// Now and then a shooting star crosses in under a second.
		final double period = 6;
		long slot = (long) Math.floor(seconds / period);
		double into = seconds - slot * period;
		if (Animations.hash(seed, (int) slot, 45) < 0.5 && into < 0.8 && h - cap > 4)
		{
			double along = into / 0.8;
			int startY = cap + 1 + (int) (Animations.hash(seed, (int) slot, 46) * Math.max(1, (h - cap) / 2));
			boolean leftToRight = Animations.hash(seed, (int) slot, 49) < 0.5;
			int head = (int) Math.floor(along * (Frame.WIDTH + 3));
			for (int tail = 0; tail < 3; tail++)
			{
				int step = head - tail;
				int x = leftToRight ? step : Frame.WIDTH - 1 - step;
				int y = startY + step / 2;
				if (y > cap)
				{
					set(img, x, y, h, tail == 0 ? 255 : tail == 1 ? 150 : 70);
				}
			}
		}
	}

	/** Where the vine's stem is in row y. */
	static int stem(int y, int seed)
	{
		return 4 + (int) Math.round(1.6 * Math.sin(y * 0.5 + seed));
	}

	/** A vine climbs to the bar's top, with leaves swaying along it and a bud at the tip that flowers near full. */
	static byte[] vine(double fill, double seconds, int seed, int h)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (fill <= 0)
		{
			return img;
		}
		// No glow behind the vine: the bud at its tip marks the level.
		int cap = (int) Math.floor(AnimatedBar.top(fill, h));
		for (int y = h - 1; y > cap; y--)
		{
			int x = stem(y, seed);
			set(img, x, y, h, 130);
			// Join the stem where it leans.
			int above = stem(y - 1, seed);
			if (above != x && y - 1 > cap)
			{
				set(img, above, y, h, 100);
			}
			// A leaf every third row, on alternating sides, swaying gently.
			if ((y + seed) % 3 == 0 && y > cap + 1)
			{
				int dir = ((y + seed) / 3) % 2 == 0 ? 1 : -1;
				double sway = Math.sin(seconds * 1.7 + y * 0.4);
				int lift = sway > 0.4 ? -1 : 0;
				// Leaves near the tip are young and small.
				boolean young = y - cap < 4;
				set(img, x + dir, y + lift, h, 200);
				if (!young)
				{
					set(img, x + 2 * dir, y + lift, h, 170);
					set(img, x + 2 * dir, y + lift - 1, h, 90);
				}
			}
		}
		// The tip: a bud that pulses gently, opening into a flower above 80 %.
		int tip = stem(cap, seed);
		int pulse = 200 + (int) Math.round(55 * (0.5 + 0.5 * Math.sin(seconds * 3)));
		set(img, tip, cap, h, pulse);
		if (fill > 0.8)
		{
			set(img, tip - 1, cap, h, 170);
			set(img, tip + 1, cap, h, 170);
			set(img, tip, cap - 1, h, 170);
			set(img, tip, cap + 1, h, 140);
		}
		return img;
	}
}
