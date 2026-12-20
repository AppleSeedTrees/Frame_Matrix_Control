package com.appleseedtrees.framematrix;

/**
 * Something a side can show. Built-in sources draw their own image; {@link #APPS}
 * shows whatever a paired app (such as the RuneLite plugin) last sent.
 */
public enum Source
{
	APPS("Images from apps (RuneLite plugin)", null, Category.OSRS),
	CPU("CPU usage", Metric.CPU, Category.SYSTEM),
	CORES("CPU cores (heatmap)", null, Category.SYSTEM),
	MEMORY("Memory usage", Metric.MEMORY, Category.SYSTEM),
	TEMPERATURE("CPU temperature", Metric.TEMPERATURE, Category.SYSTEM),
	FAN("Fan speed", Metric.FAN, Category.SYSTEM),
	NETWORK("Network traffic", Metric.NETWORK, Category.SYSTEM),
	NETWORK_DOWN("Network: download", Metric.NETWORK_DOWN, Category.SYSTEM),
	NETWORK_UP("Network: upload", Metric.NETWORK_UP, Category.SYSTEM),
	MIRROR_NETWORK("Network: upload over download", null, Category.SYSTEM),
	WIFI("Wi-Fi signal", Metric.WIFI, Category.SYSTEM),
	DISK_IO("Disk activity", Metric.DISK_IO, Category.SYSTEM),
	DISK_READ("Disk: read", Metric.DISK_READ, Category.SYSTEM),
	DISK_WRITE("Disk: write", Metric.DISK_WRITE, Category.SYSTEM),
	MIRROR_DISK("Disk: write over read", null, Category.SYSTEM),
	DISK_SPACE("Disk space used", Metric.DISK_SPACE, Category.SYSTEM),
	CPU_CLOCK("CPU clock speed", Metric.CPU_CLOCK, Category.SYSTEM),
	BATTERY("Battery charge", Metric.BATTERY, Category.SYSTEM),
	BATTERY_POWER("Battery power (watts)", Metric.BATTERY_POWER, Category.SYSTEM),
	GPU_DISCRETE("GPU: discrete (dGPU)", Metric.GPU_DISCRETE, Category.SYSTEM),
	GPU_INTEGRATED("GPU: integrated (iGPU)", Metric.GPU_INTEGRATED, Category.SYSTEM),
	GPU_SPLIT("GPU: dGPU over iGPU", null, Category.SYSTEM),
	GPU_VRAM("GPU: dGPU memory", Metric.GPU_VRAM, Category.SYSTEM),
	GPU_TEMP("GPU: dGPU temperature", Metric.GPU_TEMP, Category.SYSTEM),
	GPU_POWER("GPU: dGPU power (watts)", Metric.GPU_POWER, Category.SYSTEM),
	HITPOINTS("RuneLite: Hitpoints", Metric.HITPOINTS, Category.OSRS),
	PRAYER("RuneLite: Prayer", Metric.PRAYER, Category.OSRS),
	XP("RuneLite: XP to next level", Metric.XP, Category.OSRS),
	COMPACT("Compact: two readings", null, Category.SYSTEM),
	AUTO_ROTATE("Auto: rotate readings", null, Category.SYSTEM),
	AUTO_UNUSUAL("Auto: show what's unusual", null, Category.SYSTEM),
	ANIMATION("Animation", null, Category.ANIMATIONS),
	CLOCK("Clock", null, Category.TIME),
	DATE("Date", null, Category.TIME),
	WEATHER("Weather", null, Category.TIME),
	OFF("Off", null, Category.OTHER);

	/** The groups the window shows sources in. */
	public enum Category
	{
		SYSTEM("System monitoring"),
		OSRS("OSRS"),
		ANIMATIONS("Animations"),
		TIME("Time and weather"),
		OTHER("Other");

		private final String label;

		Category(String label)
		{
			this.label = label;
		}

		/** The sources in this group, in the order the window lists them. */
		public java.util.List<Source> sources()
		{
			java.util.List<Source> list = new java.util.ArrayList<>();
			for (Source s : Source.values())
			{
				if (s.category == this)
				{
					list.add(s);
				}
			}
			return list;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final String label;
	private final Metric metric;
	private final Category category;

	Source(String label, Metric metric, Category category)
	{
		this.label = label;
		this.metric = metric;
		this.category = category;
	}

	public Category category()
	{
		return category;
	}

	/** The reading this source draws, or null for sources that draw their own picture (apps, compact, auto, the heatmap, the mirrored pairs, the GPU split, animations, the clock) and off. */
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
