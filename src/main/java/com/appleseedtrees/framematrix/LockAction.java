package com.appleseedtrees.framematrix;

/** What the modules do while the screen is locked. */
public enum LockAction
{
	KEEP("Keep as is"),
	BLANK("Turn off"),
	BREATHING("Breathing"),
	WAVES("Waves"),
	FRACTAL("Fractal");

	private final String label;

	LockAction(String label)
	{
		this.label = label;
	}

	/** True for the slow animations, which replace what both modules show. */
	public boolean animates()
	{
		return this == BREATHING || this == WAVES || this == FRACTAL;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static LockAction parse(String value, LockAction fallback)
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
