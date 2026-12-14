package com.appleseedtrees.framematrix;

/** A reading that a side can show as flames, a dashboard or rain: from this PC, or from RuneLite. */
public enum Metric
{
	CPU("CPU", "%"),
	MEMORY("Memory", "%"),
	TEMPERATURE("Temp", "°C"),
	FAN("Fan", "00 RPM"),
	NETWORK("Network", "% of scale"),
	HITPOINTS("HP", "", true),
	PRAYER("Prayer", "", true),
	XP("XP", "%", true);

	private final String label;
	private final String unit;
	private final boolean game;

	Metric(String label, String unit)
	{
		this(label, unit, false);
	}

	Metric(String label, String unit, boolean game)
	{
		this.label = label;
		this.unit = unit;
		this.game = game;
	}

	/** True for readings that come from RuneLite rather than this PC. */
	public boolean isGame()
	{
		return game;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Short form for the window, such as "Temp 54 °C". */
	public String brief(Reading r)
	{
		if (!r.available)
		{
			return label + " --";
		}
		if (unit.isEmpty())
		{
			return label + " " + r.digits;
		}
		return label + " " + r.digits + (unit.startsWith("%") ? " " + unit : unit.startsWith("00") ? unit : " " + unit);
	}
}
