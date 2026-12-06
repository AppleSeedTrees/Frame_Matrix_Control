package com.appleseedtrees.framematrix;

/**
 * Maps the plugin's logical pixel levels (0..255) to the values sent to the
 * module. The module's own brightness stays at 255, so this table is the only
 * dimming that happens.
 *
 * <ul>
 *   <li>0 stays 0 (off).</li>
 *   <li>1..255 map to floor..peak along a gamma curve, so any lit pixel is at
 *   least {@code floor} and never vanishes, and fades look even to the eye.</li>
 * </ul>
 *
 * Defaults (peak 51, floor 3, gamma 2.2) are the values Jay picked on real
 * hardware with matrix_test.py.
 */
public final class Shading
{
	public static final int DEFAULT_PEAK = 51;
	public static final int DEFAULT_FLOOR = 3;
	public static final double DEFAULT_GAMMA = 2.2;

	private final int[] table = new int[256];
	private final int peak;
	private final int floor;
	private final double gamma;

	public Shading(int peak, int floor, double gamma)
	{
		this.peak = clamp(peak, 1, 255);
		this.floor = clamp(Math.min(floor, this.peak), 1, 255);
		this.gamma = gamma;
		table[0] = 0;
		for (int v = 1; v <= 255; v++)
		{
			double t = (v - 1) / 254.0;
			int out = this.floor + (int) Math.round((this.peak - this.floor) * Math.pow(t, gamma));
			// Never darker than the level below it.
			table[v] = Math.max(out, table[v - 1]);
		}
	}

	public static Shading defaults()
	{
		return new Shading(DEFAULT_PEAK, DEFAULT_FLOOR, DEFAULT_GAMMA);
	}

	public int map(int level)
	{
		return table[clamp(level, 0, 255)];
	}

	public int peak()
	{
		return peak;
	}

	public int floor()
	{
		return floor;
	}

	public double gamma()
	{
		return gamma;
	}

	static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(hi, v));
	}
}
