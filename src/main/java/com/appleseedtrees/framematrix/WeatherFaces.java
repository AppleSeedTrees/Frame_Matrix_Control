package com.appleseedtrees.framematrix;

import static com.appleseedtrees.framematrix.ClockArt.H;
import static com.appleseedtrees.framematrix.ClockArt.W;
import static com.appleseedtrees.framematrix.ClockArt.row;
import static com.appleseedtrees.framematrix.ClockArt.set;

/** The weather styles, each on one module. */
final class WeatherFaces
{
	/** 7x7 weather icons. */
	private static final String[] SUN = {"0001000", "0100010", "0011100", "1111111", "0011100", "0100010", "0001000"};
	private static final String[] MOON = {"0011100", "0110000", "1100000", "1100000", "1100000", "0110000", "0011100"};
	private static final String[] CLOUD = {"0000000", "0011000", "0111110", "1111111", "1111111", "0000000", "0000000"};
	private static final String[] PART = {"1001100", "0111110", "0110011", "1111111", "1111111", "0000000", "0000000"};
	private static final String[] FOG = {"0000000", "1111110", "0000000", "0111111", "0000000", "1111110", "0000000"};
	private static final String[] RAIN = {"0011000", "0111110", "1111111", "0000000", "0100100", "1001001", "0010010"};
	private static final String[] SNOW = {"0011000", "0111110", "1111111", "0000000", "0101010", "0000000", "1010101"};
	private static final String[] STORM = {"0011000", "0111110", "1111111", "0001000", "0010000", "0011100", "0000100"};

	private WeatherFaces()
	{
	}

	/**
	 * @param weather the forecast, or null when there is none yet
	 * @param seconds animation time
	 */
	static byte[] render(WeatherStyle style, Weather weather, double seconds, Side side)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (weather == null)
		{
			noForecast(img);
			return img;
		}
		switch (style)
		{
			case LIVE_SKY:
				liveSky(img, weather, seconds, side);
				break;
			case NEXT_12_HOURS:
				nextHours(img, weather);
				break;
			case RAIN_2_HOURS:
				rainSoon(img, weather, seconds);
				break;
			case WEEK:
				week(img, weather);
				break;
			case TEMPERATURE:
			default:
				temperature(img, weather);
				break;
		}
		return img;
	}

	/** Two dim dashes and a cloud outline: no forecast yet. */
	static void noForecast(byte[] img)
	{
		icon(img, CLOUD, 4, 64);
		row(img, 17, 1, 3, 90);
		row(img, 17, 5, 7, 90);
	}

	private static void icon(byte[] img, String[] g, int top, int level)
	{
		for (int r = 0; r < g.length; r++)
		{
			for (int c = 0; c < g[r].length(); c++)
			{
				if (g[r].charAt(c) == '1')
				{
					set(img, 1 + c, top + r, level);
				}
			}
		}
	}

	static String[] icon(Weather.Kind kind, boolean day)
	{
		switch (kind)
		{
			case CLEAR:
				return day ? SUN : MOON;
			case PARTLY_CLOUDY:
				return day ? PART : CLOUD;
			case FOG:
				return FOG;
			case RAIN:
				return RAIN;
			case SNOW:
				return SNOW;
			case STORM:
				return STORM;
			case CLOUDY:
			default:
				return CLOUD;
		}
	}

	/**
	 * A whole-degree temperature in small digits, centred, with a minus for
	 * below zero and a dot for degrees. Three digits (100 or more) drop the dot.
	 */
	static void degrees(byte[] img, double value, int top, int level, boolean dot)
	{
		long v = Math.round(value);
		String digits = Long.toString(Math.abs(v));
		boolean minus = v < 0;
		int chars = digits.length() + (minus ? 1 : 0);
		boolean showDot = dot && chars < 3;
		int width = chars * 4 - 1 + (showDot ? 2 : 0);
		int x = Math.max(0, (W - width) / 2);
		if (minus)
		{
			row(img, top + 2, x, x + 2, level);
			x += 4;
		}
		for (int i = 0; i < digits.length() && x < W; i++)
		{
			ClockArt.small(img, digits.charAt(i) - '0', x, top, level);
			x += 4;
		}
		if (showDot)
		{
			set(img, x, top, level * 4 / 5);
		}
	}

	/** The weather's icon, the temperature, and today's high over today's low. */
	static void temperature(byte[] img, Weather w)
	{
		icon(img, icon(w.kind(), w.day()), 2, 255);
		degrees(img, w.temperature(), 13, 255, true);
		row(img, 20, 1, W - 2, 64);
		degrees(img, w.todayHigh(), 23, 178, false);
		degrees(img, w.todayLow(), 29, 102, false);
	}

	/** The weather itself, moving: sun rays, a moon and stars, clouds, fog, rain, snow or lightning. */
	static void liveSky(byte[] img, Weather w, double t, Side side)
	{
		int seed = side == Side.RIGHT ? 7919 : 31;
		degrees(img, w.temperature(), 0, 153, true);
		int top = 7;
		Weather.Kind kind = w.kind();
		boolean cloudy = kind != Weather.Kind.CLEAR;
		if (cloudy && kind != Weather.Kind.FOG)
		{
			for (int x = 0; x < W; x++)
			{
				for (int y = top; y < top + 5; y++)
				{
					double n = 0.5 + 0.5 * Math.sin(x * 0.9 + t * 0.6 + y) * Math.cos(x * 0.4 - t * 0.3);
					set(img, x, y, (int) (255 * (0.15 + 0.3 * n * (1 - (y - top) / 6.0))));
				}
			}
		}
		if (kind == Weather.Kind.CLEAR || kind == Weather.Kind.PARTLY_CLOUDY)
		{
			double cx = kind == Weather.Kind.CLEAR ? 4 : 6;
			double cy = kind == Weather.Kind.CLEAR ? 15 : 14;
			if (w.day())
			{
				for (int x = 0; x < W; x++)
				{
					for (int y = top; y < H; y++)
					{
						double d = Math.hypot(x - cx, y - cy);
						if (d <= 2.3)
						{
							set(img, x, y, 255);
						}
						else if (d < 5.5)
						{
							double ray = 0.5 + 0.5 * Math.cos(8 * Math.atan2(y - cy, x - cx) + t * 1.5);
							set(img, x, y, (int) (153 * ray * (1 - d / 5.5)));
						}
					}
				}
			}
			else
			{
				icon(img, MOON, (int) cy - 3, 230);
				for (int i = 0; i < 8; i++)
				{
					int x = (int) (Animations.hash(seed, i, 71) * W);
					int y = top + 10 + (int) (Animations.hash(seed, i, 72) * 15);
					double tw = 0.5 + 0.5 * Math.sin(t * (0.5 + Animations.hash(seed, i, 73)) + 6.28 * Animations.hash(seed, i, 74));
					set(img, x, y, (int) (30 + 70 * tw));
				}
			}
		}
		if (kind == Weather.Kind.FOG)
		{
			for (int band = 0; band < 5; band++)
			{
				int y = top + 2 + band * 5;
				for (int x = 0; x < W; x++)
				{
					double n = 0.5 + 0.5 * Math.sin(x * 0.7 + t * (0.4 + band * 0.1) + band);
					set(img, x, y, (int) (40 + 60 * n));
				}
			}
		}
		if (kind == Weather.Kind.RAIN || kind == Weather.Kind.STORM)
		{
			// More drops the harder it rains.
			int drops = (int) Math.max(8, Math.min(28, 8 + w.precipitation() * 20));
			for (int i = 0; i < drops; i++)
			{
				double speed = 9 + 6 * Animations.hash(seed, i, 75);
				double y = (t * speed + 40 * Animations.hash(seed, i, 76)) % 26 + top + 5;
				int x = (int) (Animations.hash(seed, i, 77) * W);
				set(img, x, (int) y, 204);
				set(img, x, (int) y - 1, 90);
			}
		}
		if (kind == Weather.Kind.SNOW)
		{
			int flakes = (int) Math.max(8, Math.min(22, 8 + w.precipitation() * 20));
			for (int i = 0; i < flakes; i++)
			{
				double speed = 2.5 + 1.5 * Animations.hash(seed, i * 17 + 3, 78);
				double y = (t * speed + 40 * Animations.hash(seed, i * 29 + 7, 79)) % 26 + top + 5;
				int x = Math.floorMod((int) (Animations.hash(seed, i * 13 + 5, 80) * W + Math.sin(t * 1.3 + i)), W);
				set(img, x, (int) y, 230);
			}
		}
		if (kind == Weather.Kind.STORM && (t % 3) < 0.25)
		{
			int[][] bolt = {{4, top + 5}, {3, top + 9}, {5, top + 11}, {3, top + 16}, {5, top + 19}, {4, top + 24}};
			for (int i = 0; i + 1 < bolt.length; i++)
			{
				for (int k = 0; k <= 8; k++)
				{
					set(img, bolt[i][0] + (bolt[i + 1][0] - bolt[i][0]) * k / 8.0,
						bolt[i][1] + (bolt[i + 1][1] - bolt[i][1]) * k / 8.0, 255);
				}
			}
		}
		row(img, H - 1, 0, W - 1, 30);
	}

	/**
	 * A row for each of the next 12 hours, top to bottom: the bar's length is the
	 * temperature against the 12 hours' range, and a dot on the right means rain
	 * is likely (bright from 60 %, dim from 30 %).
	 */
	static void nextHours(byte[] img, Weather w)
	{
		double[] temps = w.hourTemperature();
		int[] rain = w.hourRainChance();
		double lo = Double.POSITIVE_INFINITY;
		double hi = Double.NEGATIVE_INFINITY;
		for (double v : temps)
		{
			if (!Double.isNaN(v))
			{
				lo = Math.min(lo, v);
				hi = Math.max(hi, v);
			}
		}
		lo -= 1;
		double span = Math.max(1, hi - lo);
		for (int i = 0; i < temps.length && i < 12; i++)
		{
			int y = 2 + i * 2 + (i / 6) * 2;
			if (!Double.isNaN(temps[i]))
			{
				int n = Math.max(1, (int) Math.round(1 + 6 * (temps[i] - lo) / span));
				row(img, y, 0, n - 1, i == 0 ? 255 : 191);
			}
			int chance = i < rain.length ? rain[i] : -1;
			set(img, W - 1, y, chance >= 60 ? 255 : chance >= 30 ? 115 : 0);
		}
		// Dim lines mark six hours and twelve hours from now.
		row(img, 15, 0, W - 1, 38);
		row(img, 29, 0, W - 1, 38);
	}

	/** Rain this heavy (millimetres in 15 minutes) or more fills a column. */
	static final double FULL_RAIN = 2.0;
	/** Less than this in 15 minutes counts as dry. */
	static final double WET = 0.1;

	/**
	 * The minutes until rain at the top (00 while it rains, dashes when none is
	 * due), then a column for each 15 minutes of the next 2 hours, as tall as the
	 * rain due in it.
	 */
	static void rainSoon(byte[] img, Weather w, double t)
	{
		double[] rain = w.rain15();
		int first = -1;
		for (int i = 0; i < rain.length; i++)
		{
			if (!Double.isNaN(rain[i]) && rain[i] >= WET)
			{
				first = i;
				break;
			}
		}
		if (first >= 0 && first * 15 < 100)
		{
			ClockArt.smallPair(img, first * 15, 0, 255);
		}
		else
		{
			row(img, 2, 1, 3, 90);
			row(img, 2, 5, 7, 90);
		}
		int base = H - 1;
		int tallest = -1;
		int tallestH = 0;
		for (int i = 0; i < 8 && i < W; i++)
		{
			double v = i < rain.length && !Double.isNaN(rain[i]) ? rain[i] : 0;
			int height = (int) Math.round(24 * Math.min(1, v / FULL_RAIN));
			for (int y = base - height; y <= base; y++)
			{
				set(img, i, y, height == 0 ? 38 : i == 0 ? 255 : 217);
			}
			if (height > tallestH)
			{
				tallestH = height;
				tallest = i;
			}
		}
		if (tallest >= 0)
		{
			int fallTo = base - tallestH - 1;
			if (fallTo > 8)
			{
				set(img, tallest, 8 + (int) ((t * 6) % (fallTo - 8)), 230);
			}
		}
	}

	/**
	 * A line for each of the next 7 days, today on top: it runs from the day's
	 * low to its high on the week's scale, with a dot below for rain, snow or
	 * sun, and a dotted line down the column for zero degrees.
	 */
	static void week(byte[] img, Weather w)
	{
		double[] lows = w.dayLow();
		double[] highs = w.dayHigh();
		int days = Math.min(7, Math.min(lows.length, highs.length));
		if (days == 0)
		{
			noForecast(img);
			return;
		}
		double lo = Double.POSITIVE_INFINITY;
		double hi = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < days; i++)
		{
			lo = Math.min(lo, lows[i]);
			hi = Math.max(hi, highs[i]);
		}
		double span = Math.max(1, hi - lo);
		double freezing = w.fahrenheit() ? 32 : 0;
		if (freezing > lo && freezing < hi)
		{
			int zx = (int) Math.round(1 + 6 * (freezing - lo) / span);
			for (int y = 0; y < H; y += 2)
			{
				set(img, zx, y, 30);
			}
		}
		for (int i = 0; i < days; i++)
		{
			int y = 1 + i * 5;
			int x0 = (int) Math.round(1 + 6 * (lows[i] - lo) / span);
			int x1 = (int) Math.round(1 + 6 * (highs[i] - lo) / span);
			row(img, y, x0, x1, 217);
			set(img, 0, y, i == 0 ? 255 : 64);
			Weather.Kind kind = Weather.kind(i < w.dayCode().length ? w.dayCode()[i] : 3);
			switch (kind)
			{
				case RAIN:
				case STORM:
					set(img, x0, y + 2, 153);
					set(img, x0 + 2, y + 2, 153);
					break;
				case SNOW:
					set(img, x0 + 1, y + 2, 230);
					break;
				case CLEAR:
					set(img, x1, y + 2, 255);
					break;
				default:
					set(img, (x0 + x1) / 2, y + 2, 90);
					break;
			}
		}
	}
}
