package com.appleseedtrees.framematrix;

/**
 * The countdown timer's bar styles and the four newer endings.
 *
 * <p>While the timer runs, each bar drains from the top as time passes. The bars
 * play on the timer's own elapsed time, so they freeze when it is paused. The
 * falling sand starts as a full bar whose bottom crumbles away, grain by grain.
 *
 * <p>Like the rest of the timer, nothing here is brighter than
 * {@link TimerFace#MAX_LEVEL}. Pure functions of their inputs.
 */
final class TimerBars
{
	private static final int W = Frame.WIDTH;
	private static final int H = Frame.HEIGHT;
	/** How much dimmer a paused bar is. */
	static final double PAUSED = 0.55;
	/** Rows per second squared that sand grains fall at. */
	static final double GRAVITY = 60;
	/** How many grains can be falling at once. */
	static final int GRAIN_STREAMS = 14;

	private TimerBars()
	{
	}

	/**
	 * One frame of a countdown bar.
	 *
	 * @param style    any style but {@link TimerStyle#WATER}, which {@link TimerFace#water} draws
	 * @param fill     fraction of the time left, 1 at the start
	 * @param elapsed  seconds the timer has run, not counting pauses
	 * @param duration the timer's length in seconds
	 * @param paused   paused bars stand still and dim
	 */
	static byte[] countdown(TimerStyle style, double fill, double elapsed, double duration, boolean paused, Side side)
	{
		fill = Math.max(0, Math.min(1, fill));
		byte[] img;
		switch (style)
		{
			case CLOUDS:
				img = AnimatedBar.render(Animation.CLOUDS, fill, elapsed, side, H);
				break;
			case HELIX:
				img = AnimatedBar.render(Animation.HELIX, fill, elapsed, side, H);
				break;
			case WAVES:
				img = AnimatedBar.render(Animation.WAVES, fill, elapsed, side, H);
				break;
			case PLASMA:
				img = AnimatedBar.render(Animation.PLASMA, fill, elapsed, side, H);
				break;
			case STARFIELD:
				img = ExtraBars.render(Style.STARFIELD, fill, elapsed, side, H);
				break;
			case FIZZ:
				img = ExtraBars.render(Style.FIZZ, fill, elapsed, side, H);
				break;
			case SAND:
				img = sand(fill, elapsed, duration, side);
				break;
			case WATER:
			default:
				throw new IllegalArgumentException("Water is drawn by TimerFace.water");
		}
		return scale(img, (paused ? PAUSED : 1) * TimerFace.MAX_LEVEL / 255.0);
	}

	/** Scale every pixel by {@code k}, so the picture keeps its shape under the timer's ceiling. */
	static byte[] scale(byte[] img, double k)
	{
		byte[] out = new byte[img.length];
		for (int i = 0; i < img.length; i++)
		{
			out[i] = (byte) Math.round((img[i] & 0xFF) * Math.max(0, k));
		}
		return out;
	}

	/** Where the bottom of the sand is, in rows from the top, at {@code elapsed} seconds into a timer of {@code duration}. */
	static double sandEdge(double elapsed, double duration)
	{
		double left = duration <= 0 ? 0 : 1 - elapsed / duration;
		return Math.max(0, Math.min(1, left)) * H;
	}

	/**
	 * Falling sand: a full bar of sand whose bottom crumbles away as time runs out,
	 * grains dropping off it and falling to the bottom of the module.
	 */
	static byte[] sand(double fill, double elapsed, double duration, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		int seed = side == Side.RIGHT ? 7919 : 31;
		double edge = fill * H;
		int full = (int) Math.floor(edge);
		double part = edge - full;
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < Math.min(H, full + 1); y++)
			{
				// A grainy texture that stays put.
				int level = 120 + (int) Math.round(80 * Animations.hash(seed + x, y, 61));
				if (y == full)
				{
					// The crumbling row: each grain hangs on for a share of the row, then lets go.
					if (Animations.hash(seed + x, y, 62) >= part)
					{
						continue;
					}
				}
				put(img, x, y, level);
			}
		}
		for (int k = 0; k < GRAIN_STREAMS; k++)
		{
			double period = 0.4 + 0.6 * Animations.hash(seed, k, 63);
			double phase = period * Animations.hash(seed, k, 64);
			long n = (long) Math.floor((elapsed + phase) / period);
			for (long m = n; m >= n - 2; m--)
			{
				double born = m * period - phase;
				if (born < 0 || born > elapsed)
				{
					continue;
				}
				double from = sandEdge(born, duration);
				if (from <= 0)
				{
					continue;
				}
				double age = elapsed - born;
				double y = from + 0.5 * GRAVITY * age * age;
				if (y >= H)
				{
					continue;
				}
				int x = (int) (Animations.hash(seed + k, (int) m, 65) * W);
				put(img, x, (int) Math.floor(y), 190);
				put(img, x, (int) Math.floor(y) - 1, 70);
			}
		}
		return img;
	}

	// --- Endings ---

	/** Fades the ending in over its first second and a half and out over its last two and a half. */
	static double envelope(double t)
	{
		double end = CountdownTimer.ENDING_MS / 1000.0;
		return Math.max(0, Math.min(1, Math.min(t / 1.5, (end - 0.1 - t) / 2.4)));
	}

	/** One frame of one of the four newer endings, {@code t} seconds after zero. */
	static byte[] ending(TimerEnding ending, double t, Side side)
	{
		double env = envelope(t);
		switch (ending)
		{
			case CLOUDS:
				return clouds(t, side, env);
			case HELIX:
				return helix(t, side, env);
			case FIZZ:
				return fizz(t, side, env);
			case STARFIELD:
				return ufo(t, side, env);
			default:
				throw new IllegalArgumentException("Not a bar ending: " + ending);
		}
	}

	/** Clouds: the clouds fill both modules and the light swells and fades, three times. */
	static byte[] clouds(double t, Side side, double env)
	{
		double swell = 0.3 + 0.7 * (0.5 - 0.5 * Math.cos(2 * Math.PI * t / 6));
		return scale(Animation.CLOUDS.render(t, side), env * swell * TimerFace.MAX_LEVEL / 255.0);
	}

	/** Helix: the helix fills both modules and pulses. */
	static byte[] helix(double t, Side side, double env)
	{
		double pulse = 0.35 + 0.65 * (0.5 + 0.5 * Math.cos(2 * Math.PI * t / 1.6));
		return scale(Animation.HELIX.render(t, side), env * pulse * TimerFace.MAX_LEVEL / 255.0);
	}

	/** How busy the soda is, 0..1: busy at the start, slow in the middle, busy again at the end. */
	static double busy(double t)
	{
		double end = CountdownTimer.ENDING_MS / 1000.0;
		return 0.5 + 0.5 * Math.cos(2 * Math.PI * t / end);
	}

	/**
	 * Bubble time: how far the bubbles have risen, so they slow down smoothly
	 * instead of jumping when their speed changes. Its rate is 0.35 to 1 times
	 * 1.6, following {@link #busy}.
	 */
	static double bubbleTime(double t)
	{
		double end = CountdownTimer.ENDING_MS / 1000.0;
		double rest = 0.35 * t + 0.65 * (0.5 * t + end / (4 * Math.PI) * Math.sin(2 * Math.PI * t / end));
		return 1.6 * rest;
	}

	/** Soda fizz: the bar fills back up and fizzes hard, calms down, then fizzes hard again. */
	static byte[] fizz(double t, Side side, double env)
	{
		double fill = 0.92 * Math.min(1, t / 1.5);
		int bubbles = 3 + (int) Math.round(busy(t) * 26);
		int seed = side == Side.RIGHT ? 7919 : 31;
		return scale(ExtraBars.fizz(fill, bubbleTime(t), seed, H, bubbles), env * TimerFace.MAX_LEVEL / 255.0);
	}

	/** Rows the UFO takes at the top of the left module. */
	static final int UFO_BOTTOM = 3;
	static final int UFO_CENTRE = 4;
	/** The brightest part of the saucer; its beam is always brighter. */
	static final int SHIP_LIGHT = 140;

	/** How far down the beam reaches, 0..1, in its six-second cycle: down, hold, back up, rest. */
	static double beam(double t)
	{
		double p = t % 6;
		if (p < 2)
		{
			return p / 2;
		}
		if (p < 3)
		{
			return 1;
		}
		if (p < 5)
		{
			return 1 - (p - 3) / 2;
		}
		return 0;
	}

	/**
	 * Starfield UFO: still stars shimmer behind a UFO that spins at the top of
	 * each module, lowering a bright beam to the bottom and drawing it back up.
	 */
	static byte[] ufo(double t, Side side, double env)
	{
		byte[] img = new byte[Frame.PIXELS];
		int seed = side == Side.RIGHT ? 7919 : 31;
		for (int i = 0; i < ExtraBars.STARS; i++)
		{
			int[] star = ExtraBars.star(i, t + 30, seed, H);
			// No stars around the saucer, so its outline stays clean.
			if (star[1] > UFO_BOTTOM + 1)
			{
				put(img, star[0], star[1], star[2] * 3 / 4);
			}
		}
		double reach = beam(t);
		if (reach > 0)
		{
			int top = UFO_BOTTOM + 1;
			int bottom = top + (int) Math.round(reach * (H - 1 - top));
			for (int y = top; y <= bottom; y++)
			{
				double spread = 1 + 2.5 * (y - top) / (double) (H - top);
				int shimmer = (int) Math.round(25 * Math.sin(t * 10 + y * 0.8));
				for (int x = 0; x < W; x++)
				{
					double d = Math.abs(x - UFO_CENTRE);
					if (d > spread)
					{
						continue;
					}
					int level = d < 0.5 ? 230 + shimmer : d < 1.5 ? 185 : 140;
					put(img, x, y, y == bottom ? 255 : level);
				}
			}
		}
		// The saucer, centred and dimmer than its beam: a dome, a rim with lights
		// running round it, and a dim underside.
		put(img, UFO_CENTRE, 0, 90);
		for (int x = UFO_CENTRE - 1; x <= UFO_CENTRE + 1; x++)
		{
			put(img, x, 1, 110);
		}
		int spin = (int) Math.floor(t * 8);
		for (int x = UFO_CENTRE - 3; x <= UFO_CENTRE + 3; x++)
		{
			put(img, x, 2, (x + spin) % 3 == 0 ? SHIP_LIGHT : 60);
		}
		for (int x = UFO_CENTRE - 2; x <= UFO_CENTRE + 2; x++)
		{
			put(img, x, UFO_BOTTOM, 45);
		}
		return scale(img, env * TimerFace.MAX_LEVEL / 255.0);
	}

	private static void put(byte[] img, int x, int y, int level)
	{
		if (x < 0 || x >= W || y < 0 || y >= H || level <= 0)
		{
			return;
		}
		int i = Frame.index(x, y);
		img[i] = (byte) Math.min(255, Math.max(img[i] & 0xFF, level));
	}
}
