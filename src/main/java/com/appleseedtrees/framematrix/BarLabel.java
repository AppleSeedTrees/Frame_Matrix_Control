package com.appleseedtrees.framematrix;

import java.util.EnumMap;
import java.util.Map;

/**
 * Makes a bar say what it is and where it has been: a small icon at the top of
 * the module (chip, thermometer, fan, battery, heart...) and a dim peak line at
 * the highest value of the last {@link #PEAK_SECONDS} seconds.
 *
 * <p>With the icon on, the bar is drawn {@link #BAR_ROWS} rows tall under it,
 * so nothing is covered.
 */
final class BarLabel
{
	/** Icon rows at the top, then one blank row, then the bar. */
	static final int ICON_ROWS = 5;
	static final int BAR_TOP = ICON_ROWS + 1;
	static final int BAR_ROWS = Frame.HEIGHT - BAR_TOP;
	static final int ICON_LEVEL = 120;
	/** The peak line: dim enough to read as a marker, never as part of the bar. */
	static final int PEAK_LEVEL = 55;
	/** How far back the peak line looks. */
	static final int PEAK_SECONDS = 30;
	/** The peak line only shows when the peak is clearly above the bar, or it would sit inside the flames. */
	static final double PEAK_MARGIN = 0.04;

	private static final String[] CHIP = {"01010", "11111", "10001", "11111", "01010"};
	private static final String[] RAM = {"11111", "10101", "11111", "01010", "00000"};
	private static final String[] THERMOMETER = {"010", "010", "010", "111", "111"};
	private static final String[] FAN = {"11001", "01010", "00100", "01010", "10011"};
	private static final String[] UP_DOWN = {"0100010", "1110010", "0100010", "0100111", "0100010"};
	private static final String[] UP = {"010", "111", "010", "010", "010"};
	private static final String[] DOWN = {"010", "010", "010", "111", "010"};
	private static final String[] WIFI = {"11111", "00000", "01110", "00000", "00100"};
	private static final String[] DISK = {"01110", "10001", "01110", "10001", "01110"};
	private static final String[] CLOCK = {"01110", "10101", "10111", "10001", "01110"};
	private static final String[] BATTERY = {"01110", "11111", "10001", "11111", "11111"};
	private static final String[] BOLT = {"00110", "01100", "11111", "00110", "01100"};
	private static final String[] LETTER_D = {"110", "101", "101", "101", "110"};
	private static final String[] LETTER_I = {"111", "010", "010", "010", "111"};
	private static final String[] HEART = {"01010", "11111", "11111", "01110", "00100"};
	private static final String[] PRAYER = {"00100", "01110", "11111", "01110", "00100"};
	private static final String[] XP = {"1010110", "1010101", "0100110", "1010100", "1010100"};
	/** A small D drawn to the left of an icon marks the dGPU's own readings. */
	private static final String[] SMALL_D = {"000", "110", "101", "110", "000"};

	private static final Map<Metric, String[]> ICONS = new EnumMap<>(Metric.class);

	static
	{
		ICONS.put(Metric.CPU, CHIP);
		ICONS.put(Metric.MEMORY, RAM);
		ICONS.put(Metric.TEMPERATURE, THERMOMETER);
		ICONS.put(Metric.FAN, FAN);
		ICONS.put(Metric.NETWORK, UP_DOWN);
		ICONS.put(Metric.NETWORK_DOWN, DOWN);
		ICONS.put(Metric.NETWORK_UP, UP);
		ICONS.put(Metric.WIFI, WIFI);
		ICONS.put(Metric.DISK_IO, DISK);
		ICONS.put(Metric.DISK_SPACE, DISK);
		ICONS.put(Metric.DISK_READ, beside(DISK, DOWN));
		ICONS.put(Metric.DISK_WRITE, beside(DISK, UP));
		ICONS.put(Metric.CPU_CLOCK, CLOCK);
		ICONS.put(Metric.BATTERY, BATTERY);
		ICONS.put(Metric.BATTERY_POWER, BOLT);
		ICONS.put(Metric.GPU_DISCRETE, LETTER_D);
		ICONS.put(Metric.GPU_INTEGRATED, LETTER_I);
		ICONS.put(Metric.GPU_VRAM, withD(RAM));
		ICONS.put(Metric.GPU_TEMP, withD(THERMOMETER));
		ICONS.put(Metric.GPU_POWER, withD(BOLT));
		ICONS.put(Metric.HITPOINTS, HEART);
		ICONS.put(Metric.PRAYER, PRAYER);
		ICONS.put(Metric.XP, XP);
	}

	private BarLabel()
	{
	}

	/** The small D, a gap, then the icon. */
	private static String[] withD(String[] icon)
	{
		return beside(SMALL_D, icon);
	}

	/** Two icons side by side with a one-column gap. */
	private static String[] beside(String[] a, String[] b)
	{
		String[] out = new String[ICON_ROWS];
		for (int y = 0; y < ICON_ROWS; y++)
		{
			out[y] = a[y] + "0" + b[y];
		}
		return out;
	}

	/** The icon for a reading: one string per row, '1' lit. */
	static String[] icon(Metric metric)
	{
		String[] icon = ICONS.get(metric);
		return icon == null ? CHIP : icon;
	}

	/** Draw a reading's icon, centred, in the top {@link #ICON_ROWS} rows. */
	static void drawIcon(byte[] img, Metric metric)
	{
		String[] icon = icon(metric);
		int left = (Frame.WIDTH - icon[0].length()) / 2;
		for (int y = 0; y < icon.length; y++)
		{
			for (int x = 0; x < icon[y].length(); x++)
			{
				if (icon[y].charAt(x) == '1')
				{
					img[Frame.index(left + x, y)] = (byte) ICON_LEVEL;
				}
			}
		}
	}

	/** Move a picture drawn in rows {@code 0 .. BAR_ROWS - 1} down under the icon. */
	static byte[] belowIcon(byte[] bar)
	{
		byte[] img = new byte[Frame.PIXELS];
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < BAR_ROWS; y++)
			{
				img[Frame.index(x, y + BAR_TOP)] = bar[Frame.index(x, y)];
			}
		}
		return img;
	}

	/** True when the peak is far enough above the bar to be worth marking. */
	static boolean showPeak(double fill, double peak)
	{
		return peak - fill > PEAK_MARGIN;
	}

	/**
	 * Draw the peak line across one row, only on pixels darker than the line,
	 * so it never dims a flame or a raindrop that passes through it.
	 */
	static void peakRow(byte[] img, int row)
	{
		if (row < 0 || row >= Frame.HEIGHT)
		{
			return;
		}
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			int i = Frame.index(x, row);
			if ((img[i] & 0xFF) < PEAK_LEVEL)
			{
				img[i] = (byte) PEAK_LEVEL;
			}
		}
	}

	/** Highest value in recent history and now, ignoring gaps. */
	static double peak(double now, double[] history)
	{
		double peak = now;
		for (double h : history)
		{
			if (!Double.isNaN(h))
			{
				peak = Math.max(peak, h);
			}
		}
		return Math.max(0, Math.min(1, peak));
	}
}
