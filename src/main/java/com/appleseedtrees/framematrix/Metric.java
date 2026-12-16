package com.appleseedtrees.framematrix;

/** A reading that a side can show as flames, a dashboard or rain: from this PC, or from RuneLite. */
public enum Metric
{
	CPU("CPU", "%"),
	MEMORY("Memory", "%"),
	TEMPERATURE("Temp", "°C"),
	FAN("Fan", "00 RPM"),
	NETWORK("Network", "% of scale"),
	HITPOINTS("HP", "", Origin.GAME),
	PRAYER("Prayer", "", Origin.GAME),
	XP("XP", "%", Origin.GAME),
	/** The discrete graphics card (the Radeon RX 7700S in the Framework 16 expansion bay). */
	GPU_DISCRETE("dGPU", "%", Origin.GPU),
	/** The graphics built into the processor (the Radeon 780M), which drives the laptop screen. */
	GPU_INTEGRATED("iGPU", "%", Origin.GPU);

	/** Where a reading comes from, so the app can ask the right reader. */
	enum Origin
	{
		PC,
		GAME,
		GPU
	}

	private final String label;
	private final String unit;
	private final Origin origin;

	Metric(String label, String unit)
	{
		this(label, unit, Origin.PC);
	}

	Metric(String label, String unit, Origin origin)
	{
		this.label = label;
		this.unit = unit;
		this.origin = origin;
	}

	/** True for readings that come from RuneLite rather than this PC. */
	public boolean isGame()
	{
		return origin == Origin.GAME;
	}

	/** True for the graphics card readings, which {@link GpuStats} reads from Linux sysfs. */
	public boolean isGpu()
	{
		return origin == Origin.GPU;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Short form for the window, such as "Temp 54 °C". */
	public String brief(Reading r)
	{
		if (r.asleep)
		{
			return label + " asleep";
		}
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
