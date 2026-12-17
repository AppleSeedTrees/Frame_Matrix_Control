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
	GPU_INTEGRATED("iGPU", "%", Origin.GPU),
	/** Video memory in use on the discrete card. */
	GPU_VRAM("dGPU memory", "%", Origin.GPU),
	/** The discrete card's temperature (edge sensor). */
	GPU_TEMP("dGPU temp", "°C", Origin.GPU),
	/** The discrete card's power draw. */
	GPU_POWER("dGPU power", "W", Origin.GPU),
	BATTERY("Battery", "%", Origin.LINUX),
	/** Watts going into or out of the battery. */
	BATTERY_POWER("Battery power", "W", Origin.LINUX),
	NETWORK_DOWN("Download", "% of scale", Origin.LINUX),
	NETWORK_UP("Upload", "% of scale", Origin.LINUX),
	WIFI("Wi-Fi signal", "%", Origin.LINUX),
	DISK_IO("Disk activity", "% of scale", Origin.LINUX),
	DISK_SPACE("Disk used", "%", Origin.LINUX),
	DISK_READ("Disk read", "% of scale", Origin.LINUX),
	DISK_WRITE("Disk write", "% of scale", Origin.LINUX),
	/** Average clock of all cores; the dashboard shows hundreds of MHz. */
	CPU_CLOCK("CPU clock", "00 MHz", Origin.LINUX);

	/** Where a reading comes from, so the app can ask the right reader. */
	enum Origin
	{
		PC,
		GAME,
		GPU,
		/** Plain files under /sys and /proc, read by {@link LinuxStats}. */
		LINUX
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

	/**
	 * True when a reading near full is a warning, so the dashboard blinks its
	 * number above 90 %. Not for RuneLite readings, the battery or Wi-Fi, where
	 * full is good.
	 */
	public boolean blinksWhenHigh()
	{
		return !isGame() && this != BATTERY && this != WIFI;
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

	/** True for readings that {@link LinuxStats} takes from /sys and /proc. */
	public boolean isLinux()
	{
		return origin == Origin.LINUX;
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
		return label + " " + r.digits + (unit.startsWith("00") ? unit : " " + unit);
	}
}
