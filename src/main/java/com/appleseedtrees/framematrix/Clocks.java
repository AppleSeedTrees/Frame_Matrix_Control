package com.appleseedtrees.framematrix;

import static com.appleseedtrees.framematrix.ClockArt.H;
import static com.appleseedtrees.framematrix.ClockArt.W;
import static com.appleseedtrees.framematrix.ClockArt.row;
import static com.appleseedtrees.framematrix.ClockArt.set;

import java.time.LocalDateTime;

/**
 * The clock styles, each drawn on one module from the time alone, so either
 * side can show any of them. The sun styles also need the day's sunrise and
 * sunset.
 */
final class Clocks
{
	private Clocks()
	{
	}

	/**
	 * @param now  local time, with fractions of a second for the moving parts
	 * @param side which module, so stars and sparkles differ between the two
	 * @param sun  today's sunrise and sunset; only the sun styles use it
	 */
	static byte[] render(ClockStyle style, LocalDateTime now, Side side, SunTimes sun)
	{
		int h = now.getHour();
		int m = now.getMinute();
		int s = now.getSecond();
		double frac = now.getNano() / 1e9;
		byte[] img = new byte[Frame.PIXELS];
		switch (style)
		{
			case BIG_DIGITS:
				bigDigits(img, h, m, s, frac);
				break;
			case FLIP:
				flip(img, h, m, s, frac);
				break;
			case BINARY:
				binary(img, h, m, s);
				break;
			case BARS:
				bars(img, h, m, s, frac);
				break;
			case DIAL:
				dial(img, h, m, s, frac);
				break;
			case PENDULUM:
				pendulum(img, h, m, s, frac);
				break;
			case WATER:
				water(img, h, m, s, frac);
				break;
			case HOURGLASS:
				hourglass(img, h, m, s, frac);
				break;
			case SUN_AND_MOON:
				sunAndMoon(img, h, m, s, frac, side, sun);
				break;
			case DOT_GRID:
				dotGrid(img, h, m, s, frac);
				break;
			case SUNRISE:
				sunrise(img, h, m, s, frac, side, sun);
				break;
			case SMALL_DIGITS:
			default:
				return ClockFace.render(now.toLocalTime());
		}
		return img;
	}

	/** A dim line along the bottom row that grows through the minute. */
	private static void secondsLine(byte[] img, int s)
	{
		row(img, H - 1, 0, s * W / 60, 90);
	}

	/** Large hours over minutes, a colon that blinks each second and a seconds line. */
	static void bigDigits(byte[] img, int h, int m, int s, double frac)
	{
		ClockArt.bigPair(img, h, 3, 255);
		ClockArt.bigPair(img, m, 19, 255);
		int colon = frac < 0.5 ? 255 : 64;
		set(img, 4, 13, colon);
		set(img, 4, 15, colon);
		secondsLine(img, s);
	}

	/** Seconds into a minute that a digit takes to roll over. */
	static final double ROLL_SECONDS = 0.8;

	/** Big digits that roll down, like a flip board, when they change at the top of a minute. */
	static void flip(byte[] img, int h, int m, int s, double frac)
	{
		double p = s == 0 ? Math.min(1, frac / ROLL_SECONDS) : 1;
		int prevM = (m + 59) % 60;
		int prevH = m == 0 ? (h + 23) % 24 : h;
		int[] now = {h / 10, h % 10, m / 10, m % 10};
		int[] before = {prevH / 10, prevH % 10, prevM / 10, prevM % 10};
		int[] left = {0, 5, 0, 5};
		int[] top = {3, 3, 19, 19};
		for (int i = 0; i < 4; i++)
		{
			if (p >= 1 || now[i] == before[i])
			{
				ClockArt.big(img, now[i], left[i], top[i], 255);
				continue;
			}
			int off = (int) Math.round(p * (ClockArt.BIG_H + 1));
			int y = top[i];
			ClockArt.bigClipped(img, before[i], left[i], y + off, 255, y, y + ClockArt.BIG_H);
			ClockArt.bigClipped(img, now[i], left[i], y + off - ClockArt.BIG_H - 1, 255, y, y + ClockArt.BIG_H);
		}
		// A faint hinge between the hours and the minutes, as on a flip board.
		row(img, 14, 0, W - 1, 30);
		secondsLine(img, s);
	}

	/** One column of dots per digit of the hours, minutes and seconds, bottom dot worth 1, top worth 8. */
	static void binary(byte[] img, int h, int m, int s)
	{
		int[] digits = {h / 10, h % 10, m / 10, m % 10, s / 10, s % 10};
		int[] xs = {0, 1, 3, 4, 6, 7};
		for (int i = 0; i < digits.length; i++)
		{
			for (int bit = 0; bit < 4; bit++)
			{
				int y = 29 - bit * 7;
				int level = ((digits[i] >> bit) & 1) == 1 ? 255 : 46;
				set(img, xs[i], y, level);
				set(img, xs[i], y + 1, level);
			}
		}
		ClockArt.smallPair(img, h, 0, 128);
	}

	/** Three bars that rise through the day, the hour and the minute, with the hour on top. */
	static void bars(byte[] img, int h, int m, int s, double frac)
	{
		double[] values = {(h + m / 60.0) / 24, (m + s / 60.0) / 60, (s + frac) / 60};
		for (int i = 0; i < 3; i++)
		{
			int top = (int) Math.round(H - 1 - (H - 8) * values[i]);
			for (int y = top; y < H; y++)
			{
				set(img, i * 3, y, i < 2 ? 217 : 128);
				set(img, i * 3 + 1, y, i < 2 ? 217 : 128);
			}
		}
		ClockArt.smallPair(img, h, 0, 153);
	}

	/** A small clock face with hands and a seconds dot, the time in digits below. */
	static void dial(byte[] img, int h, int m, int s, double frac)
	{
		double cx = 4;
		double cy = 8;
		double r = 4.2;
		for (int a = 0; a < 360; a += 6)
		{
			double t = Math.toRadians(a);
			set(img, cx + r * Math.sin(t), cy - r * Math.cos(t), a % 30 == 0 ? 153 : 77);
		}
		hand(img, cx, cy, Math.toRadians((h % 12 + m / 60.0) * 30), 2.2, 255);
		hand(img, cx, cy, Math.toRadians((m + s / 60.0) * 6), 3.6, 204);
		double sec = Math.toRadians((s + frac) * 6);
		set(img, cx + 4 * Math.sin(sec), cy - 4 * Math.cos(sec), 255);
		set(img, (int) cx, (int) cy, 255);
		ClockArt.smallPair(img, h, 18, 230);
		ClockArt.smallPair(img, m, 25, 230);
	}

	private static void hand(byte[] img, double cx, double cy, double angle, double length, int level)
	{
		for (int i = 1; i <= (int) (length * 4); i++)
		{
			double d = i / 4.0;
			set(img, cx + d * Math.sin(angle), cy - d * Math.cos(angle), level);
		}
	}

	/** The time on top and a pendulum underneath that swings once a second. */
	static void pendulum(byte[] img, int h, int m, int s, double frac)
	{
		ClockArt.smallPair(img, h, 1, 255);
		ClockArt.smallPair(img, m, 7, 255);
		row(img, 13, 0, W - 1, 77);
		double angle = 0.22 * Math.cos(Math.PI * (s + frac));
		double px = 4;
		double py = 14;
		int length = 16;
		for (int i = 1; i < length * 3; i++)
		{
			double d = i / 3.0;
			set(img, px + d * Math.sin(angle), py + d * Math.cos(angle), 115);
		}
		long bx = Math.round(px + length * Math.sin(angle));
		long by = Math.round(py + length * Math.cos(angle));
		set(img, (int) bx, (int) by, 255);
		set(img, (int) bx - 1, (int) by, 255);
		set(img, (int) bx + 1, (int) by, 255);
		set(img, (int) bx, (int) by - 1, 255);
		set(img, (int) bx, (int) by + 1, 255);
	}

	/** Water that rises through the hour, with a drop falling in from the spout each second. */
	static void water(byte[] img, int h, int m, int s, double frac)
	{
		ClockArt.smallPair(img, h, 1, 230);
		int level = (int) Math.round(H - 1 - (H - 10) * (m + s / 60.0) / 60);
		for (int y = level; y < H; y++)
		{
			for (int x = 0; x < W; x++)
			{
				double wave = 0.5 + 0.5 * Math.sin(x * 0.9 + (s + frac) * 2 + y * 0.3);
				set(img, x, y, y > level ? (int) (255 * (0.35 + 0.25 * wave)) : 204);
			}
		}
		set(img, 4, 8, 153);
		int drop = 9 + (int) (frac * frac * (level - 9));
		if (drop < level)
		{
			set(img, 4, drop, 255);
		}
		else
		{
			set(img, 3, level - 1, 178);
			set(img, 5, level - 1, 178);
		}
	}

	private static final int GLASS_TOP = 7;
	private static final int GLASS_NECK = 20;
	private static final int GLASS_BOTTOM = 33;

	/** Half the inside width of the hourglass at row y. */
	private static int glassHalf(int y)
	{
		if (y <= GLASS_NECK)
		{
			return Math.max(0, (int) Math.round(3.0 * (GLASS_NECK - y) / (GLASS_NECK - GLASS_TOP)));
		}
		return Math.max(0, (int) Math.round(3.0 * (y - GLASS_NECK) / (GLASS_BOTTOM - GLASS_NECK)));
	}

	/** Sand that drains through the hour, trickling through the neck, with the hour on top. */
	static void hourglass(byte[] img, int h, int m, int s, double frac)
	{
		ClockArt.smallPair(img, h, 0, 230);
		for (int y = GLASS_TOP; y <= GLASS_BOTTOM; y++)
		{
			int w = glassHalf(y) + 1;
			set(img, 4 - w, y, 64);
			set(img, 4 + w, y, 64);
		}
		row(img, GLASS_TOP, 0, W - 1, 102);
		row(img, GLASS_BOTTOM, 0, W - 1, 102);
		double gone = (m + s / 60.0) / 60;
		int topSand = GLASS_TOP + 1 + (int) Math.round((GLASS_NECK - GLASS_TOP - 1) * gone);
		for (int y = topSand; y < GLASS_NECK; y++)
		{
			int w = glassHalf(y);
			row(img, y, 4 - w, 4 + w, 230);
		}
		int pile = (int) Math.round((GLASS_BOTTOM - GLASS_NECK - 1) * gone);
		for (int y = GLASS_BOTTOM - pile; y < GLASS_BOTTOM; y++)
		{
			int w = glassHalf(y);
			row(img, y, 4 - w, 4 + w, 230);
		}
		int fall = (int) ((s + frac) * 8);
		for (int y = GLASS_NECK; y < GLASS_BOTTOM - pile; y++)
		{
			if (Math.floorMod(y - fall, 3) == 0)
			{
				set(img, 4, y, 255);
			}
		}
	}

	/** A round sun, three pixels across with a soft rim. */
	private static void sunDisc(byte[] img, double cx, double cy, int belowRow)
	{
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < Math.min(H, belowRow); y++)
			{
				double d = (x - cx) * (x - cx) + (y - cy) * (y - cy);
				if (d <= 5.5)
				{
					set(img, x, y, 255);
				}
				else if (d <= 10)
				{
					set(img, x, y, 77);
				}
			}
		}
	}

	/** A crescent moon. */
	private static void moon(byte[] img, double cx, double cy, int belowRow)
	{
		for (int x = 0; x < W; x++)
		{
			for (int y = 0; y < Math.min(H, belowRow); y++)
			{
				double d = (x - cx) * (x - cx) + (y - cy) * (y - cy);
				double bite = (x - cx - 1.5) * (x - cx - 1.5) + (y - cy + 0.8) * (y - cy + 0.8);
				if (d <= 4.5 && bite > 3.2)
				{
					set(img, x, y, 230);
				}
			}
		}
	}

	/** A few stars that twinkle slowly; each side has its own. */
	private static void stars(byte[] img, double t, Side side, int belowRow)
	{
		int seed = side == Side.RIGHT ? 7919 : 31;
		for (int i = 0; i < 9; i++)
		{
			int x = (int) (Animations.hash(seed, i, 61) * W);
			int y = 2 + (int) (Animations.hash(seed, i, 62) * Math.max(1, belowRow - 4));
			double tw = 0.5 + 0.5 * Math.sin(t * (0.5 + Animations.hash(seed, i, 63)) + 6.28 * Animations.hash(seed, i, 64));
			set(img, x, y, (int) (30 + 60 * tw));
		}
	}

	/** A sun that arcs across the sky from sunrise to sunset; by night a moon crosses among stars. */
	static void sunAndMoon(byte[] img, int h, int m, int s, double frac, Side side, SunTimes sun)
	{
		int horizon = 30;
		row(img, horizon, 0, W - 1, 77);
		for (int y = horizon + 1; y < H - 1; y++)
		{
			row(img, y, 0, W - 1, 26);
		}
		double hour = h + m / 60.0 + s / 3600.0;
		double p = sun.progress(hour);
		double x = 1 + 7 * p;
		double y = horizon - 2 - Math.sin(Math.PI * p) * 24;
		if (sun.isDay(hour))
		{
			sunDisc(img, x, y, horizon);
		}
		else
		{
			stars(img, h * 3600 + m * 60 + s + frac, side, horizon);
			moon(img, x, y, horizon);
		}
		secondsLine(img, s);
	}

	/** How far below the horizon the sun or moon starts, so it rises into view. */
	private static final double RISE_DEPTH = 3;

	/**
	 * The sun rises over a horizon, with a soft glow at dawn and dusk, climbs to
	 * noon and sets; in the evening the moon rises among stars. The hour shows
	 * dimly at the top.
	 */
	static void sunrise(byte[] img, int h, int m, int s, double frac, Side side, SunTimes sun)
	{
		int horizon = 27;
		double hour = h + m / 60.0 + s / 3600.0;
		ClockArt.smallPair(img, h, 0, 140);
		if (sun.normal())
		{
			for (double edge : new double[] {sun.rise(), sun.set()})
			{
				double d = Math.abs(((hour - edge + 12) % 24 + 24) % 24 - 12);
				if (d < 1.2)
				{
					double k = 1 - d / 1.2;
					for (int y = horizon - 6; y < horizon; y++)
					{
						row(img, y, 0, W - 1, (int) (90 * k * (1 - (horizon - y) / 6.0)));
					}
				}
			}
		}
		double p = sun.progress(hour);
		// The body starts and ends a little below the horizon, so it rises into view.
		double lift = Math.sin(Math.PI * p);
		double y = horizon + RISE_DEPTH - lift * (20 + RISE_DEPTH);
		if (sun.isDay(hour))
		{
			sunDisc(img, 4, y, horizon);
		}
		else
		{
			stars(img, h * 3600 + m * 60 + s + frac, side, horizon - 2);
			moon(img, 4, y, horizon);
		}
		row(img, horizon, 0, W - 1, 115);
		for (int g = horizon + 1; g < H; g++)
		{
			row(img, g, 0, W - 1, 18);
		}
	}

	/** A pip for each hour, a dot for each minute, and a spark that runs once round the edge each minute. */
	static void dotGrid(byte[] img, int h, int m, int s, double frac)
	{
		int hours = h % 12 == 0 ? 12 : h % 12;
		for (int k = 0; k < 12; k++)
		{
			set(img, 2 + k % 6, 1 + (k / 6) * 2, k < hours ? 255 : 26);
		}
		for (int k = 0; k < 60; k++)
		{
			int col = k % 6;
			int rowN = k / 6;
			set(img, 1 + col + (col >= 3 ? 1 : 0), 31 - rowN * 2, k < m ? 217 : 20);
		}
		int perimeter = 2 * (W - 1) + 2 * (H - 1);
		int at = (int) ((s + frac) / 60 * perimeter);
		int[] tail = {255, 128, 51};
		for (int k = 0; k < tail.length; k++)
		{
			int[] xy = edge(Math.floorMod(at - k, perimeter));
			set(img, xy[0], xy[1], tail[k]);
		}
	}

	/** The i-th pixel round the module's edge, clockwise from the top left. */
	static int[] edge(int i)
	{
		if (i < W - 1)
		{
			return new int[] {i, 0};
		}
		i -= W - 1;
		if (i < H - 1)
		{
			return new int[] {W - 1, i};
		}
		i -= H - 1;
		if (i < W - 1)
		{
			return new int[] {W - 1 - i, H - 1};
		}
		i -= W - 1;
		return new int[] {0, H - 1 - i};
	}
}
