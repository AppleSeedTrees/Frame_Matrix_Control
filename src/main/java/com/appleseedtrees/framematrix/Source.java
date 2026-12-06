package com.appleseedtrees.framematrix;

/**
 * Something a side can show. Built-in sources draw their own image; {@link #APPS}
 * shows whatever a paired app (such as the RuneLite plugin) last sent.
 */
public enum Source
{
	APPS("From apps (RuneLite)", null),
	CPU("CPU usage", Metric.CPU),
	MEMORY("Memory usage", Metric.MEMORY),
	TEMPERATURE("CPU temperature", Metric.TEMPERATURE),
	FAN("Fan speed", Metric.FAN),
	NETWORK("Network traffic", Metric.NETWORK),
	COMPACT("Compact: two readings", null),
	CLOCK("Clock", null),
	OFF("Off", null);

	private final String label;
	private final Metric metric;

	Source(String label, Metric metric)
	{
		this.label = label;
		this.metric = metric;
	}

	/** The PC reading this source draws, or null for apps, compact, the clock and off. */
	public Metric metric()
	{
		return metric;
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
