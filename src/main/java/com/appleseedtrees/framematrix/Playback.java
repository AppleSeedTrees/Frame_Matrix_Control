package com.appleseedtrees.framematrix;

/** How a drawn animation repeats. */
public enum Playback
{
	/** 1, 2, 3, 1, 2, 3 ... */
	LOOP("Loop"),
	/** 1, 2, 3, 2, 1, 2, 3 ... */
	BOUNCE("Bounce (forward and back)");

	private final String label;

	Playback(String label)
	{
		this.label = label;
	}

	/**
	 * Which frame shows at this step, for an animation of {@code frames} frames.
	 * Bouncing doesn't show the end frames twice in a row.
	 */
	public int frameAt(long step, int frames)
	{
		if (frames <= 1)
		{
			return 0;
		}
		if (this == LOOP)
		{
			return (int) Math.floorMod(step, (long) frames);
		}
		int period = 2 * frames - 2;
		int i = (int) Math.floorMod(step, (long) period);
		return i < frames ? i : period - i;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static Playback parse(String value, Playback fallback)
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
