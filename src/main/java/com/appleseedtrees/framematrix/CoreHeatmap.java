package com.appleseedtrees.framematrix;

import java.util.List;

/**
 * Every CPU thread at once: one column per core, one row per sample, the newest
 * at the bottom, brightness for load. A busy game shows as a few bright
 * columns; a compile lights the whole module.
 *
 * <p>The Framework 16's 16 threads become 8 columns, each the average of a
 * core's two threads. With more threads than columns, neighbours share a column.
 */
final class CoreHeatmap
{
	/** Loads below this show as dark, so an idle core doesn't glitter. */
	static final double IDLE = 0.03;
	/** The dimmest lit pixel, so a light load is still visible. */
	static final int MIN_LEVEL = 18;
	static final int NO_DATA_LEVEL = 100;

	private CoreHeatmap()
	{
	}

	/** Threads per column: 1 for up to 9 threads, 2 for up to 18, and so on. */
	static int groupSize(int threads)
	{
		return Math.max(1, (threads + Frame.WIDTH - 1) / Frame.WIDTH);
	}

	static int columns(int threads)
	{
		int g = groupSize(threads);
		return (threads + g - 1) / g;
	}

	static int level(double load)
	{
		if (Double.isNaN(load) || load < IDLE)
		{
			return 0;
		}
		return Math.max(MIN_LEVEL, (int) Math.round(255 * Math.min(1, load)));
	}

	/**
	 * @param newestFirst one array of per-thread loads (0..1) per sample, newest
	 *                    first; empty when there are no readings yet
	 */
	static byte[] render(List<double[]> newestFirst)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (newestFirst.isEmpty() || newestFirst.get(0).length == 0)
		{
			Digits.drawDashes(img, 14, 1, NO_DATA_LEVEL);
			return img;
		}
		int threads = newestFirst.get(0).length;
		int group = groupSize(threads);
		int cols = columns(threads);
		int left = (Frame.WIDTH - cols) / 2;
		for (int age = 0; age < Math.min(Frame.HEIGHT, newestFirst.size()); age++)
		{
			double[] loads = newestFirst.get(age);
			if (loads.length != threads)
			{
				// The CPU count changed (a CPU taken offline): older rows no longer line up.
				break;
			}
			int y = Frame.HEIGHT - 1 - age;
			for (int c = 0; c < cols; c++)
			{
				double sum = 0;
				int n = 0;
				for (int t = c * group; t < Math.min(threads, (c + 1) * group); t++)
				{
					sum += loads[t];
					n++;
				}
				img[Frame.index(left + c, y)] = (byte) level(sum / n);
			}
		}
		return img;
	}
}
