package com.appleseedtrees.framematrix;

/**
 * Something a side can show. Built-in sources draw their own image; {@link #APPS}
 * shows whatever a paired app (such as the RuneLite plugin) last sent.
 */
public enum Source
{
	APPS("From apps (RuneLite)"),
	CPU("CPU usage (flames)"),
	MEMORY("Memory (dashboard)"),
	CLOCK("Clock"),
	OFF("Off");

	private final String label;

	Source(String label)
	{
		this.label = label;
	}

	public String label()
	{
		return label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Parse a saved setting, falling back when it is missing or unknown. */
	public static Source parse(String value, Source fallback)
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
