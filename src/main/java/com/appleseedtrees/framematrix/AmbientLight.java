package com.appleseedtrees.framematrix;

/**
 * Turns room light into a brightness factor, so the modules dim in a dark room
 * and come back to the Brightness setting in daylight. The factor glides, so a
 * hand passing over the sensor doesn't make the modules flicker.
 */
final class AmbientLight
{
	/** At or below this the modules run at {@link #DARK_FACTOR} of the Brightness setting. */
	static final double DARK_LUX = 5;
	/** At or above this they run at the full setting. */
	static final double BRIGHT_LUX = 400;
	static final double DARK_FACTOR = 0.3;
	/** Share of the way to the new factor taken each tick: about 3 seconds to settle. */
	static final double EASE = 0.08;

	private double factor = 1;

	/** The target factor for a light level, on a log scale between dark and bright. */
	static double target(double lux)
	{
		if (lux < 0)
		{
			return 1;
		}
		if (lux <= DARK_LUX)
		{
			return DARK_FACTOR;
		}
		if (lux >= BRIGHT_LUX)
		{
			return 1;
		}
		double t = Math.log(lux / DARK_LUX) / Math.log(BRIGHT_LUX / DARK_LUX);
		return DARK_FACTOR + (1 - DARK_FACTOR) * t;
	}

	/** Move toward the target for this light level and return the factor to use now. */
	double step(double lux, boolean on)
	{
		double goal = on ? target(lux) : 1;
		factor += (goal - factor) * EASE;
		if (Math.abs(goal - factor) < 0.002)
		{
			factor = goal;
		}
		return factor;
	}
}
