package com.appleseedtrees.framematrix;

import java.util.Arrays;

/**
 * The last few dozen samples of one reading, one a second, for the waterfall
 * style. A sample of {@code NaN} means there was no reading then (a sensor that
 * is missing, or a graphics card that was asleep).
 */
final class History
{
	/** One sample per row of a module. */
	static final int SIZE = Frame.HEIGHT;

	private final double[] samples = new double[SIZE];
	private int newest = -1;
	private int count;

	History()
	{
		Arrays.fill(samples, Double.NaN);
	}

	synchronized void add(double value)
	{
		newest = (newest + 1) % SIZE;
		samples[newest] = value;
		count = Math.min(SIZE, count + 1);
	}

	/** How many samples have been taken, up to {@link #SIZE}. */
	synchronized int count()
	{
		return count;
	}

	/**
	 * Up to {@code n} samples, newest first. Ages with no sample yet are {@code NaN}.
	 */
	synchronized double[] newestFirst(int n)
	{
		double[] out = new double[n];
		for (int age = 0; age < n; age++)
		{
			out[age] = age < count ? samples[Math.floorMod(newest - age, SIZE)] : Double.NaN;
		}
		return out;
	}
}
