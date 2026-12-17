package com.appleseedtrees.framematrix;

/** The calm animation the countdown timer plays when it reaches zero. */
public enum TimerEnding
{
	RIPPLES("Ripples"),
	TIDE("Tide"),
	SWELL("Swell"),
	CLOUDS("Clouds"),
	STARFIELD("Starfield UFO"),
	HELIX("Helix"),
	FIZZ("Soda fizz");

	private final String label;

	TimerEnding(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Parse a saved setting, falling back when it is missing or unknown. */
	public static TimerEnding parse(String value, TimerEnding fallback)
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
