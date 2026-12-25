package com.appleseedtrees.framematrix;

/** How the clock looks on one module. */
public enum ClockStyle
{
	SMALL_DIGITS("Small digits"),
	BIG_DIGITS("Big digits"),
	FLIP("Flip clock"),
	BINARY("Binary"),
	BARS("Bar clock"),
	DIAL("Dial"),
	PENDULUM("Pendulum"),
	WATER("Water clock"),
	HOURGLASS("Hourglass"),
	SUN_AND_MOON("Sun and moon"),
	DOT_GRID("Dot grid"),
	SUNRISE("Sunrise and sunset");

	private final String label;

	ClockStyle(String label)
	{
		this.label = label;
	}

	/** Whether the style follows the sun, so the window asks where you are. */
	public boolean usesSun()
	{
		return this == SUN_AND_MOON || this == SUNRISE;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static ClockStyle parse(String value, ClockStyle fallback)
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
