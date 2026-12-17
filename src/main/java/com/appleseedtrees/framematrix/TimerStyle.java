package com.appleseedtrees.framematrix;

/** What the countdown timer drains while it runs. */
public enum TimerStyle
{
	WATER("Ocean water"),
	CLOUDS("Clouds"),
	STARFIELD("Starfield"),
	HELIX("Helix"),
	WAVES("Waves"),
	PLASMA("Plasma"),
	FIZZ("Soda fizz"),
	SAND("Falling sand");

	private final String label;

	TimerStyle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Parse a saved setting, falling back when it is missing or unknown. */
	public static TimerStyle parse(String value, TimerStyle fallback)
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
