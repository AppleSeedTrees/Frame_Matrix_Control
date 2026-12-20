package com.appleseedtrees.framematrix;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * When the sun rises and sets on a day at a place, worked out on the laptop
 * with NOAA's short formula (good to a minute or two). No internet needed.
 *
 * @param rise local hour of sunrise, such as 7.9; NaN when the sun never rises or never sets
 * @param set  local hour of sunset
 * @param up   during a day with no sunrise or sunset: true when the sun stays up, false when it stays down
 */
record SunTimes(double rise, double set, boolean up)
{
	/** Sunrise and sunset in this offset's local hours. */
	static SunTimes on(LocalDate date, double latitude, double longitude, ZoneOffset offset)
	{
		double gamma = 2 * Math.PI / 365 * (date.getDayOfYear() - 1);
		double eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(gamma) - 0.032077 * Math.sin(gamma)
			- 0.014615 * Math.cos(2 * gamma) - 0.040849 * Math.sin(2 * gamma));
		double decl = 0.006918 - 0.399912 * Math.cos(gamma) + 0.070257 * Math.sin(gamma)
			- 0.006758 * Math.cos(2 * gamma) + 0.000907 * Math.sin(2 * gamma)
			- 0.002697 * Math.cos(3 * gamma) + 0.00148 * Math.sin(3 * gamma);
		double lat = Math.toRadians(Math.max(-89.9, Math.min(89.9, latitude)));
		double cosHa = Math.cos(Math.toRadians(90.833)) / (Math.cos(lat) * Math.cos(decl)) - Math.tan(lat) * Math.tan(decl);
		if (cosHa > 1)
		{
			return new SunTimes(Double.NaN, Double.NaN, false);
		}
		if (cosHa < -1)
		{
			return new SunTimes(Double.NaN, Double.NaN, true);
		}
		double ha = Math.toDegrees(Math.acos(cosHa));
		double offsetMin = offset.getTotalSeconds() / 60.0;
		double riseMin = 720 - 4 * (longitude + ha) - eqTime + offsetMin;
		double setMin = 720 - 4 * (longitude - ha) - eqTime + offsetMin;
		return new SunTimes(wrap(riseMin / 60), wrap(setMin / 60), true);
	}

	private static double wrap(double hour)
	{
		return ((hour % 24) + 24) % 24;
	}

	/** Whether the sun rises and sets on this day. */
	boolean normal()
	{
		return !Double.isNaN(rise);
	}

	/** Whether the sun is up at this local hour. */
	boolean isDay(double hour)
	{
		if (!normal())
		{
			return up;
		}
		return rise < set ? hour >= rise && hour < set : hour >= rise || hour < set;
	}

	/** How far through the day (sunrise to sunset) or the night (sunset to sunrise) the hour is, 0..1. */
	double progress(double hour)
	{
		if (!normal())
		{
			return (hour % 24) / 24;
		}
		double from = isDay(hour) ? rise : set;
		double to = isDay(hour) ? set : rise;
		double span = ((to - from) % 24 + 24) % 24;
		double into = ((hour - from) % 24 + 24) % 24;
		return span <= 0 ? 0 : Math.min(1, into / span);
	}
}
