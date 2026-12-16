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

	/** Gamma at the Contrast slider's far right: dim pixels sink much further below bright ones. */
	static final double MAX_CONTRAST_GAMMA = 5.0;

	/**
	 * Shading for a peak (from the Brightness slider) and a contrast, 0..100 (from
	 * the Contrast slider). Contrast 0 is the original look (gamma 2.2, floor 3).
	 * Raising it steepens the curve, so the brightest pixels stay at the peak while
	 * dim ones get darker, and lowers the floor to the module's dimmest step, 1.
	 */
	public static Shading forContrast(int peak, int contrast)
	{
		double c = clamp(contrast, 0, 100) / 100.0;
		double gamma = DEFAULT_GAMMA + (MAX_CONTRAST_GAMMA - DEFAULT_GAMMA) * c;
		int floor = Math.max(1, (int) Math.round(DEFAULT_FLOOR - 4 * c));
		return new Shading(peak, floor, gamma);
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
