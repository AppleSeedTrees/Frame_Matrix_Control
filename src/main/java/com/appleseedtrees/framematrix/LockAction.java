package com.appleseedtrees.framematrix;

/** What the modules do while the screen is locked. */
public enum LockAction
{
	KEEP("Keep as is"),
	BLANK("Turn off"),
	ANIMATION("Play an animation");

	private final String label;

	LockAction(String label)
	{
		this.label = label;
	}

	/** True when the lock screen plays an animation on both modules. */
	public boolean animates()
	{
		return this == ANIMATION;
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
			// Before animations had their own list, each lock animation was its own choice.
			return Animation.parse(value, null) != null || "fractal".equalsIgnoreCase(value.trim())
				? ANIMATION : fallback;
		}
	}
}
