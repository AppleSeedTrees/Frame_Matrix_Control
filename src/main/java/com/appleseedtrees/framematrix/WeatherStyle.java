package com.appleseedtrees.framematrix;

/** How the weather looks on one module. */
public enum WeatherStyle
{
	TEMPERATURE("Temperature"),
	LIVE_SKY("Live sky"),
	NEXT_12_HOURS("Next 12 hours"),
	RAIN_2_HOURS("Rain next 2 hours"),
	WEEK("Week ahead");

	private final String label;

	WeatherStyle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static WeatherStyle parse(String value, WeatherStyle fallback)
	{
		if (value == null)
		{
			return fallback;
		}
		try
		{
			return valueOf(value.trim().toUpperCase());
		}
		catch (IllegalArgumentException e)
		{
			return fallback;
		}
	}
}
