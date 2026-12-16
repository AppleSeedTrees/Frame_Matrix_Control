package com.appleseedtrees.framematrix;

import java.util.ArrayDeque;
import java.util.Deque;

/** How raw readings become bar fills. Kept apart from OSHI so they can be tested. */
final class Scales
{
	private Scales()
	{
	}

	/** The hottest a bar goes: 100 °C fills it. */
	static final double TEMP_MAX = 100;

	/**
	 * Temperature runs from this computer's normal idle up to 100 °C. Idle is the
	 * coolest reading seen since the app started, kept between 20 and 60 °C.
	 */
	static final class Temperature
	{
		private double idle = Double.NaN;

		Reading update(double celsius)
		{
			if (Double.isNaN(celsius) || celsius <= 0)
			{
				return Reading.unavailable("No CPU temperature sensor found");
			}
			idle = Double.isNaN(idle) ? celsius : Math.min(idle, celsius);
			double floor = Math.max(20, Math.min(60, idle));
			double fraction = (celsius - floor) / (TEMP_MAX - floor);
			int c = (int) Math.round(celsius);
			return new Reading(fraction, c, c + " °C (idle " + Math.round(floor) + " °C)", true);
		}
	}

	/** Fan speed against the fastest seen so far, and at least 4000 RPM. */
	static final class Fan
	{
		static final int MIN_FULL_SCALE = 4000;
		private int max = MIN_FULL_SCALE;

		Reading update(int[] rpms)
		{
			if (rpms == null || rpms.length == 0)
			{
				return Reading.unavailable("No fan sensor found");
			}
			int rpm = 0;
			for (int r : rpms)
			{
				rpm = Math.max(rpm, r);
			}
			max = Math.max(max, rpm);
			return new Reading(rpm / (double) max, (int) Math.round(rpm / 100.0),
				String.format("%,d RPM (shown in hundreds)", rpm), true);
		}
	}

	/**
	 * Network traffic, scaled like Windows Task Manager: the bar's full scale is
	 * the smallest step that fits the busiest moment of the last minute.
	 */
	static final class Network
	{
		static final long WINDOW_MS = 60_000;
		/** Full-scale steps in bits per second. */
		static final long[] STEPS = {
			100_000L, 500_000L, 1_000_000L, 5_000_000L, 10_000_000L, 50_000_000L, 100_000_000L,
			500_000_000L, 1_000_000_000L, 5_000_000_000L, 10_000_000_000L,
		};

		private final Deque<double[]> history = new ArrayDeque<>();

		Reading update(long nowMs, double bitsPerSecond)
		{
			bitsPerSecond = Math.max(0, bitsPerSecond);
			history.addLast(new double[]{nowMs, bitsPerSecond});
			while (!history.isEmpty() && nowMs - history.peekFirst()[0] > WINDOW_MS)
			{
				history.removeFirst();
			}
			double peak = 0;
			for (double[] h : history)
			{
				peak = Math.max(peak, h[1]);
			}
			long scale = scaleFor(peak);
			double fraction = bitsPerSecond / scale;
			int percent = (int) Math.round(fraction * 100);
			return new Reading(fraction, percent,
				rate(bitsPerSecond) + " of " + rate(scale) + " (number shows % of scale)", true);
		}

		static long scaleFor(double peak)
		{
			for (long s : STEPS)
			{
				if (peak <= s)
				{
					return s;
				}
			}
			return STEPS[STEPS.length - 1];
		}

		static String rate(double bps)
		{
			if (bps >= 1e9)
			{
				return trim(bps / 1e9) + " Gbit/s";
			}
			if (bps >= 1e6)
			{
				return trim(bps / 1e6) + " Mbit/s";
			}
			return trim(bps / 1e3) + " kbit/s";
		}

		static String trim(double v)
		{
			return v >= 10 || v == Math.floor(v) ? Long.toString(Math.round(v)) : String.format("%.1f", v);
		}
	}

	/**
	 * Disk activity, read plus write, scaled like {@link Network}: the full scale
	 * is the smallest step that fits the busiest moment of the last minute.
	 */
	static final class Disk
	{
		/** Full-scale steps in bytes per second. */
		static final long[] STEPS = {
			1_000_000L, 5_000_000L, 10_000_000L, 50_000_000L, 100_000_000L, 500_000_000L,
			1_000_000_000L, 5_000_000_000L, 10_000_000_000L,
		};

		private final Deque<double[]> history = new ArrayDeque<>();

		Reading update(long nowMs, double bytesPerSecond)
		{
			bytesPerSecond = Math.max(0, bytesPerSecond);
			history.addLast(new double[]{nowMs, bytesPerSecond});
			while (!history.isEmpty() && nowMs - history.peekFirst()[0] > Network.WINDOW_MS)
			{
				history.removeFirst();
			}
			double peak = 0;
			for (double[] h : history)
			{
				peak = Math.max(peak, h[1]);
			}
			long scale = STEPS[STEPS.length - 1];
			for (long st : STEPS)
			{
				if (peak <= st)
				{
					scale = st;
					break;
				}
			}
			double fraction = bytesPerSecond / scale;
			int percent = (int) Math.round(fraction * 100);
			return new Reading(fraction, percent,
				size(bytesPerSecond) + "/s of " + size(scale) + "/s (number shows % of scale)", true);
		}

		/** Bytes in GB, MB or kB, as file managers show them. */
		static String size(double bytes)
		{
			if (bytes >= 1e12)
			{
				return Network.trim(bytes / 1e12) + " TB";
			}
			if (bytes >= 1e9)
			{
				return Network.trim(bytes / 1e9) + " GB";
			}
			if (bytes >= 1e6)
			{
				return Network.trim(bytes / 1e6) + " MB";
			}
			return Network.trim(bytes / 1e3) + " kB";
		}
	}
}
