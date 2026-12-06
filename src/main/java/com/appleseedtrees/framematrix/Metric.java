package com.appleseedtrees.framematrix;

/** A PC reading that a side can show as flames, a dashboard or rain. */
public enum Metric
{
	CPU("CPU", "%"),
	MEMORY("Memory", "%"),
	TEMPERATURE("Temp", "°C"),
	FAN("Fan", "00 RPM"),
	NETWORK("Network", "% of scale");

	private final String label;
	private final String unit;

	Metric(String label, String unit)
	{
		this.label = label;
		this.unit = unit;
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
		return label + " " + r.digits + (unit.startsWith("%") ? " " + unit : unit.startsWith("00") ? unit : " " + unit);
	}
}
