package com.appleseedtrees.framematrix;

/**
 * How each built-in {@link Animation} is drawn. Everything here is a function of
 * time alone (random-looking parts come from a hash of position and time), so
 * any frame can be drawn on its own and the two modules never drift apart.
 */
final class Animations
{
	static final int W = Frame.WIDTH;
	static final int H = Frame.HEIGHT;

	private Animations()
	{
	}

	static byte[] render(Animation a, double t, Side side)
	{
		float[] img = new float[Frame.PIXELS];
		int s = side == Side.RIGHT ? 1 : 0;
		switch (a)
		{
			case BREATHING:
				breathing(img, t, s);
				break;
			case WAVES:
				waves(img, t, s);
				break;
			case RAIN:
				rain(img, t, s);
				break;
			case STARFIELD:
				starfield(img, t, s);
				break;
			case TWINKLE:
				twinkle(img, t, s);
				break;
			case EMBERS:
				embers(img, t, s);
				break;
			case CODE_RAIN:
				codeRain(img, t, s);
				break;
			case PLASMA:
				plasma(img, t, s);
				break;
			case LAVA_LAMP:
				lavaLamp(img, t, s);
				break;
			case AURORA:
				aurora(img, t, s);
				break;
			case BOUNCING_BALL:
				bouncingBall(img, t, s);
				break;
			case COMET:
				comet(img, t, s);
				break;
			case RIPPLES:
				ripples(img, t, s);
				break;
			case STRIPES:
				stripes(img, t, s);
				break;
			case TUNNEL:
				tunnel(img, t, s);
				break;
			case HELIX:
				helix(img, t, s);
				break;
			case CLOUDS:
				clouds(img, t, s);
				break;
			case LIFE:
				life(img, t, s);
				break;
			case PENDULUMS:
				pendulums(img, t, s);
				break;
			case HEARTBEAT:
				heartbeat(img, t, s);
				break;
			default:
				break;
		}
		byte[] out = new byte[Frame.PIXELS];
		for (int i = 0; i < out.length; i++)
		{
			out[i] = (byte) Math.round(255 * clamp(img[i]));
		}
		return out;
	}

	// --- Helpers ---

	static double clamp(double v)
	{
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	/** A repeatable random number in [0, 1) for three whole numbers. */
	static double hash(int a, int b, int c)
	{
		long h = mix(a + 0x9E3779B97F4A7C15L);
		h = mix(h ^ (b + 0xC2B2AE3D27D4EB4FL));
		h = mix(h ^ (c + 0x165667B19E3779F9L));
		return (h >>> 11) / (double) (1L << 53);
	}

	/** SplitMix64's finaliser: every input bit moves about half the output bits. */
	private static long mix(long h)
	{
		h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return h ^ (h >>> 31);
	}

	/** Smooth value noise in [0, 1]. */
	static double noise(double x, double y, int seed)
	{
		int x0 = (int) Math.floor(x);
		int y0 = (int) Math.floor(y);
		double fx = x - x0;
		double fy = y - y0;
		double sx = fx * fx * (3 - 2 * fx);
		double sy = fy * fy * (3 - 2 * fy);
		double a = hash(x0, y0, seed);
		double b = hash(x0 + 1, y0, seed);
		double c = hash(x0, y0 + 1, seed);
		double d = hash(x0 + 1, y0 + 1, seed);
		return (a + (b - a) * sx) + ((c + (d - c) * sx) - (a + (b - a) * sx)) * sy;
	}

	/** Light a pixel by at least v; off-module pixels are ignored. */
	static void lift(float[] img, int x, int y, double v)
	{
		if (x < 0 || x >= W || y < 0 || y >= H)
		{
			return;
		}
		int i = Frame.index(x, y);
		if (img[i] < v)
		{
			img[i] = (float) v;
		}
	}

	/** A soft dot at a fractional position, spread over its neighbours. */
	static void dot(float[] img, double cx, double cy, double radius, double v)
	{
		for (int x = (int) Math.floor(cx - radius - 1); x <= (int) Math.ceil(cx + radius + 1); x++)
		{
			for (int y = (int) Math.floor(cy - radius - 1); y <= (int) Math.ceil(cy + radius + 1); y++)
			{
				double d = Math.hypot(x - cx, y - cy);
				double k = clamp(1 - (d - radius) / 1.0);
				if (k > 0)
				{
					lift(img, x, y, v * k);
				}
			}
		}
	}

	// --- The animations ---

	/** A soft glow that swells from the middle and fades, every 6 seconds. */
	static void breathing(float[] img, double t, int side)
	{
		double phase = (t + side * 0.6) / 6.0 * 2 * Math.PI;
		double breath = 0.5 - 0.5 * Math.cos(phase);
		double reach = 4 + 13 * breath;
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double d = Math.hypot((x - 4) * 2.2, y - 16.5);
				double v = Math.max(0, 1 - d / reach);
				img[Frame.index(x, y)] = (float) (v * v * (0.35 + 0.65 * breath));
			}
		}
	}

	/** Gentle swells rolling up the modules, crossing at a slight angle. */
	static void waves(float[] img, double t, int side)
	{
		double offset = side * 3.1;
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double a = Math.sin(y * 0.45 + t * 0.9 + x * 0.25 + offset);
				double b = Math.sin(y * 0.21 - t * 0.4 - x * 0.35 + offset * 0.5);
				double v = clamp((a + 0.6 * b + 1.6) / 3.2);
				img[Frame.index(x, y)] = (float) Math.pow(v, 2.5);
			}
		}
	}

	/** Drops falling at different speeds, each with a short tail. */
	static void rain(float[] img, double t, int side)
	{
		for (int x = 0; x < W; x++)
		{
			for (int k = 0; k < 2; k++)
			{
				int seed = side * 100 + x * 2 + k;
				double speed = 14 + 12 * hash(seed, 1, 7);
				double period = H + 10 + 30 * hash(seed, 2, 7);
				double pos = t * speed + period * hash(seed, 3, 7);
				double head = pos % period - 4;
				for (int tail = 0; tail < 4; tail++)
				{
					int y = (int) Math.floor(head) - tail;
					lift(img, x, y, tail == 0 ? 1.0 : 0.45 / tail);
				}
			}
		}
	}

	/** Stars rushing past, the near ones faster, brighter and streaked. */
	static void starfield(float[] img, double t, int side)
	{
		for (int i = 0; i < 16; i++)
		{
			int seed = side * 100 + i;
			double depth = hash(seed, 1, 3);
			double speed = 3 + 26 * depth * depth;
			double period = 50;
			double pos = t * speed + period * hash(seed, 2, 3);
			int cycle = (int) Math.floor(pos / period);
			double y = pos - cycle * period - 8;
			int x = (int) Math.floor(hash(seed, cycle, 4) * W);
			double v = 0.25 + 0.75 * depth;
			int streak = (int) Math.round(speed / 9);
			for (int k = 0; k <= streak; k++)
			{
				lift(img, x, (int) Math.floor(y) - k, v * (1 - k / (streak + 1.0)));
			}
		}
	}

	/** Scattered pixels that sparkle and fade, each on its own clock. */
	static void twinkle(float[] img, double t, int side)
	{
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double h = hash(x + side * 50, y, 11);
				double period = 2 + 4 * hash(x, y + side * 50, 12);
				double phase = t / period + h;
				int cycle = (int) Math.floor(phase);
				// Each pixel sparkles in only some of its cycles, so the pattern keeps changing.
				if (hash(x, y * 7 + side, cycle) > 0.3)
				{
					continue;
				}
				double f = phase - cycle;
				double v = Math.pow(Math.max(0, Math.sin(f * Math.PI)), 6);
				img[Frame.index(x, y)] = (float) v;
			}
		}
	}

	/** Sparks drifting up from a low glow, fading as they rise. */
	static void embers(float[] img, double t, int side)
	{
		for (int x = 0; x < W; x++)
		{
			for (int y = H - 4; y < H; y++)
			{
				double n = noise(x * 0.7 + side * 9, t * 1.5 + y * 0.6, 21);
				double base = (y - (H - 5)) / 4.0;
				img[Frame.index(x, y)] = (float) (base * (0.25 + 0.45 * n));
			}
		}
		for (int i = 0; i < 14; i++)
		{
			int seed = side * 100 + i;
			double life = 2.5 + 2.5 * hash(seed, 1, 5);
			double pos = t / life + hash(seed, 2, 5);
			int cycle = (int) Math.floor(pos);
			double f = pos - cycle;
			double rise = 0.6 + 0.4 * hash(seed, cycle, 6);
			double y = H - 2 - f * H * rise;
			double x = 1 + 6 * hash(seed, cycle, 7) + Math.sin(t * 2.3 + i) * 0.9;
			dot(img, x, y, 0.2, Math.pow(1 - f, 1.4));
		}
	}

	/** Bright heads falling down every column, trailing flickering code. */
	static void codeRain(float[] img, double t, int side)
	{
		for (int x = 0; x < W; x++)
		{
			int seed = side * 100 + x;
			double speed = 7 + 8 * hash(seed, 1, 9);
			int trail = 8 + (int) (8 * hash(seed, 2, 9));
			double period = H + trail + 15 * hash(seed, 3, 9);
			double head = (t * speed + period * hash(seed, 4, 9)) % period;
			int hy = (int) Math.floor(head);
			int flick = (int) Math.floor(t * 9);
			for (int k = 0; k <= trail; k++)
			{
				int y = hy - k;
				if (y < 0 || y >= H)
				{
					continue;
				}
				double v = k == 0 ? 1.0 : 0.55 * (1 - k / (trail + 1.0));
				if (k > 0)
				{
					v *= 0.55 + 0.45 * hash(x + side * 9, y, flick / (1 + k % 3));
				}
				lift(img, x, y, v);
			}
		}
	}

	/** Overlapping sine fields: soft bright and dark patches that slide and swirl. */
	static void plasma(float[] img, double t, int side)
	{
		double yo = side * 20;
		double cy = 17 + 10 * Math.sin(t * 0.31);
		double cx = 4 + 3 * Math.cos(t * 0.23);
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double yy = y + yo;
				double v = Math.sin(x * 0.35 + t * 0.9)
					+ Math.sin(yy * 0.16 + t * 0.6)
					+ Math.sin((x + yy) * 0.12 + t * 0.45)
					+ Math.sin(Math.hypot(x - cx, (y - cy) * 0.8) * 0.4 - t);
				double band = 0.5 + 0.5 * Math.sin(v * 1.3);
				img[Frame.index(x, y)] = (float) Math.pow(band, 2.4);
			}
		}
	}

	/** Blobs that drift up and down, merging and pulling apart. */
	static void lavaLamp(float[] img, double t, int side)
	{
		double[][] blobs = new double[4][3];
		for (int i = 0; i < blobs.length; i++)
		{
			int seed = side * 10 + i;
			double speed = 0.12 + 0.12 * hash(seed, 1, 13);
			blobs[i][0] = 4 + 2.6 * Math.sin(t * 0.21 * (1 + i * 0.3) + i * 1.7);
			blobs[i][1] = 16.5 + 13 * Math.sin(t * speed * 2 * Math.PI / 3 + hash(seed, 2, 13) * 6.28);
			blobs[i][2] = 1.5 + 0.9 * hash(seed, 3, 13);
		}
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double f = 0;
				for (double[] b : blobs)
				{
					double d2 = (x - b[0]) * (x - b[0]) + (y - b[1]) * (y - b[1]) + 0.01;
					f += b[2] * b[2] / d2;
				}
				// A bright rim and a softer middle, so each blob reads as a shape.
				double edge = clamp((f - 0.8) / 0.4);
				double inner = 1 - 0.35 * clamp((f - 1.5) / 1.5);
				img[Frame.index(x, y)] = (float) (edge * inner);
			}
		}
	}

	/**
	 * Northern lights: a bright lower edge that ripples sideways, with rays
	 * fading up from it and drifting along.
	 */
	static void aurora(float[] img, double t, int side)
	{
		double xo = side * 9;
		for (int x = 0; x < W; x++)
		{
			double xx = x + xo;
			double edge = 23 + 4 * Math.sin(xx * 0.38 + t * 0.55) + 2.5 * Math.sin(xx * 0.9 - t * 0.37);
			double r = noise(xx * 0.9 - t * 0.8, t * 0.25, 51);
			double rays = 0.1 + 0.9 * r * r;
			double length = 3 + 9 * noise(xx * 0.5 + t * 0.3, 3.7, 52);
			for (int y = 0; y < H; y++)
			{
				double v = y <= edge ? Math.exp(-(edge - y) / length) : Math.exp(-(y - edge) * 1.6);
				img[Frame.index(x, y)] = (float) (v * rays);
			}
		}
	}

	/** A ball that bounces off the floor and walls, leaving a short trail. */
	static void bouncingBall(float[] img, double t, int side)
	{
		double t0 = t + side * 0.8;
		for (int k = 5; k >= 0; k--)
		{
			double tt = t0 - k * 0.04;
			double[] p = ballAt(tt);
			dot(img, p[0], p[1], k == 0 ? 0.9 : 0.4, k == 0 ? 1.0 : 0.35 * (1 - k / 6.0));
		}
	}

	private static double[] ballAt(double t)
	{
		// Sideways: back and forth between the walls.
		double span = W - 1.6;
		double xs = (t * 3.3) % (2 * span);
		double x = 0.8 + (xs < span ? xs : 2 * span - xs);
		// Up and down: a fall under gravity, bouncing off the bottom.
		double bounce = 1.6;
		double f = (t % bounce) / bounce;
		double y = (H - 1.5) - 30 * 4 * f * (1 - f);
		return new double[] {x, y};
	}

	/** A bright head racing round the module's edge with a fading tail. */
	static void comet(float[] img, double t, int side)
	{
		int perimeter = 2 * (W + H) - 4;
		double head = (t * 22) % perimeter;
		if (side == 1)
		{
			head = perimeter - head;
		}
		for (int k = 0; k < 14; k++)
		{
			double p = side == 1 ? head + k : head - k;
			int[] xy = edge(((int) Math.floor(p) % perimeter + perimeter) % perimeter);
			lift(img, xy[0], xy[1], k == 0 ? 1.0 : 0.7 * Math.pow(1 - k / 14.0, 1.5));
		}
	}

	/** A position round the edge: along the top, down the right, back along the bottom, up the left. */
	static int[] edge(int p)
	{
		if (p < W)
		{
			return new int[] {p, 0};
		}
		p -= W - 1;
		if (p < H)
		{
			return new int[] {W - 1, p};
		}
		p -= H - 1;
		if (p < W)
		{
			return new int[] {W - 1 - p, H - 1};
		}
		p -= W - 1;
		return new int[] {0, H - 1 - p};
	}

	/** Drops landing at random spots, each sending out a fading ring. */
	static void ripples(float[] img, double t, int side)
	{
		double every = 1.7;
		int now = (int) Math.floor(t / every);
		for (int k = 0; k < 4; k++)
		{
			int drop = now - k;
			double age = t - drop * every;
			double cx = 1 + 6 * hash(drop, side, 17);
			double cy = 4 + 26 * hash(drop, side, 18);
			double r = age * 7;
			double fade = Math.exp(-age * 0.75);
			for (int x = 0; x < W; x++)
			{
				for (int y = 0; y < H; y++)
				{
					double d = Math.hypot(x - cx, y - cy);
					double v = fade * clamp(1 - Math.abs(d - r) / 1.3);
					int i = Frame.index(x, y);
					img[i] = (float) Math.min(1, img[i] + v);
				}
			}
			if (age < 0.25)
			{
				dot(img, cx, cy, 0.3, 1 - age * 3);
			}
		}
	}

	/** Diagonal stripes climbing the module, like a barber's pole. */
	static void stripes(float[] img, double t, int side)
	{
		double dir = side == 1 ? -1 : 1;
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double phase = (y + dir * x * 0.9) / 7.0 + t * 0.7;
				double v = 0.5 + 0.5 * Math.sin(phase * 2 * Math.PI);
				img[Frame.index(x, y)] = (float) Math.pow(v, 3);
			}
		}
	}

	/** Rectangles flying out from the middle, as if falling down a tunnel. */
	static void tunnel(float[] img, double t, int side)
	{
		double cy = 16.5 + 4 * Math.sin(t * 0.4 + side * 2);
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double d = Math.max(Math.abs(x - 4) * 3.8, Math.abs(y - cy));
				double phase = Math.log(d + 1.5) * 1.6 - t * 1.0;
				double ring = Math.pow(0.5 + 0.5 * Math.cos(phase * 2 * Math.PI), 6);
				double depth = clamp(d / 14);
				img[Frame.index(x, y)] = (float) (ring * (0.2 + 0.8 * depth));
			}
		}
	}

	/** Two strands twisting round each other, scrolling up, with rungs between them. */
	static void helix(float[] img, double t, int side)
	{
		for (int y = 0; y < H; y++)
		{
			double phase = (y + t * 5 + side * 7) * 2 * Math.PI / 15;
			double a = 4 + 3.4 * Math.sin(phase);
			double b = 4 - 3.4 * Math.sin(phase);
			double front = Math.cos(phase);
			if ((y + (int) Math.floor(t * 5)) % 3 == 0)
			{
				for (int x = (int) Math.ceil(Math.min(a, b)); x <= (int) Math.floor(Math.max(a, b)); x++)
				{
					lift(img, x, y, 0.18);
				}
			}
			strand(img, a, y, front > 0 ? 1.0 : 0.4);
			strand(img, b, y, front > 0 ? 0.4 : 1.0);
		}
	}

	private static void strand(float[] img, double x, int y, double v)
	{
		int x0 = (int) Math.floor(x);
		double f = x - x0;
		lift(img, x0, y, v * (1 - f));
		lift(img, x0 + 1, y, v * f);
	}

	/** A zoomed-in sky of soft clouds drifting by. */
	static void clouds(float[] img, double t, int side)
	{
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				double nx = (x + side * 12) * 0.22 + t * 0.12;
				double ny = y * 0.22 - t * 0.55;
				double n = 0.55 * noise(nx, ny, 31) + 0.3 * noise(nx * 2.1, ny * 2.1, 32) + 0.15 * noise(nx * 4.3, ny * 4.3, 33);
				double v = clamp((n - 0.38) / 0.4);
				img[Frame.index(x, y)] = (float) (v * v * (3 - 2 * v));
			}
		}
	}

	/** Conway's Game of Life on a wrapped grid, reseeded every so often. */
	static void life(float[] img, double t, int side)
	{
		final double step = 0.4;
		final int epoch = 70;
		long gen = (long) Math.floor(t / step);
		int round = (int) Math.floorDiv(gen, epoch);
		int age = (int) (gen - (long) round * epoch);
		boolean[] now = new boolean[Frame.PIXELS];
		for (int i = 0; i < now.length; i++)
		{
			now[i] = hash(i, round, 40 + side) < 0.33;
		}
		boolean[] before = now.clone();
		for (int g = 0; g < age; g++)
		{
			before = now;
			now = lifeStep(now);
		}
		for (int i = 0; i < now.length; i++)
		{
			img[i] = now[i] ? 0.85f : before[i] ? 0.15f : 0f;
		}
		// Fade the last few generations out, and the new round in.
		if (age >= epoch - 3)
		{
			for (int i = 0; i < img.length; i++)
			{
				img[i] *= (epoch - age) / 4f;
			}
		}
	}

	static boolean[] lifeStep(boolean[] cells)
	{
		boolean[] next = new boolean[cells.length];
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < H; y++)
			{
				int n = 0;
				for (int dx = -1; dx <= 1; dx++)
				{
					for (int dy = -1; dy <= 1; dy++)
					{
						if ((dx != 0 || dy != 0) && cells[Frame.index((x + dx + W) % W, (y + dy + H) % H)])
						{
							n++;
						}
					}
				}
				boolean alive = cells[Frame.index(x, y)];
				next[Frame.index(x, y)] = n == 3 || (alive && n == 2);
			}
		}
		return next;
	}

	/** Nine pendulums of slightly different lengths, drifting in and out of step. */
	static void pendulums(float[] img, double t, int side)
	{
		double cycle = 40;
		for (int x = 0; x < W; x++)
		{
			int i = side == 1 ? W - 1 - x : x;
			double swings = 18 + i;
			double y = 16.5 + 15 * Math.sin(2 * Math.PI * swings * t / cycle);
			for (int k = 6; k >= 1; k--)
			{
				double yk = 16.5 + 15 * Math.sin(2 * Math.PI * swings * (t - k * 0.04) / cycle);
				lift(img, x, (int) Math.round(yk), 0.3 * (1 - k / 7.0));
			}
			// The bob, spread over the two rows it sits between.
			int y0 = (int) Math.floor(y);
			double f = y - y0;
			lift(img, x, y0, 1 - 0.6 * f);
			lift(img, x, y0 + 1, 0.4 + 0.6 * f);
		}
	}

	/** A heart trace scrolling down the module, the newest beat at the top. */
	static void heartbeat(float[] img, double t, int side)
	{
		double rowsPerSecond = 22;
		int prev = -1;
		for (int y = 0; y < H; y++)
		{
			double when = t - y / rowsPerSecond + side * 0.5;
			double x = 2.5 + 1.8 * beat(when);
			int xi = (int) Math.round(Math.max(0, Math.min(W - 1, x)));
			double v = 0.15 + 0.85 * Math.pow(1 - y / (double) H, 1.6);
			if (prev < 0)
			{
				lift(img, xi, y, v);
			}
			else
			{
				for (int xx = Math.min(prev, xi); xx <= Math.max(prev, xi); xx++)
				{
					lift(img, xx, y, v);
				}
			}
			prev = xi;
		}
	}

	/** The shape of one heartbeat, repeating once a second: a small bump, the sharp spike, a later bump. */
	static double beat(double t)
	{
		double f = t - Math.floor(t);
		return 0.4 * bump(f, 0.10, 0.03)
			- 0.9 * bump(f, 0.22, 0.02)
			+ 3.0 * bump(f, 0.27, 0.028)
			- 1.4 * bump(f, 0.32, 0.022)
			+ 0.7 * bump(f, 0.50, 0.05);
	}

	private static double bump(double f, double at, double width)
	{
		double d = (f - at) / width;
		return Math.exp(-d * d);
	}
}
