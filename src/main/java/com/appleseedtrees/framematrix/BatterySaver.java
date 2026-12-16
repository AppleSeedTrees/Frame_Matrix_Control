package com.appleseedtrees.framematrix;

/** What the modules do on battery once the charge drops to the chosen level. */
public enum BatterySaver
{
	OFF("Keep as is"),
	DIM("Dim to half"),
	BLANK("Turn off");

	private final String label;

	BatterySaver(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Parse a saved setting, falling back when it is missing or unknown. */
	public static BatterySaver parse(String value, BatterySaver fallback)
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
