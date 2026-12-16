package com.appleseedtrees.framematrix;

/**
 * Something a side can show. Built-in sources draw their own image; {@link #APPS}
 * shows whatever a paired app (such as the RuneLite plugin) last sent.
 */
public enum Source
{
	APPS("Images from apps", null),
	CPU("CPU usage", Metric.CPU),
	CORES("CPU cores (heatmap)", null),
	MEMORY("Memory usage", Metric.MEMORY),
	TEMPERATURE("CPU temperature", Metric.TEMPERATURE),
	FAN("Fan speed", Metric.FAN),
	NETWORK("Network traffic", Metric.NETWORK),
	NETWORK_DOWN("Network: download", Metric.NETWORK_DOWN),
	NETWORK_UP("Network: upload", Metric.NETWORK_UP),
	MIRROR_NETWORK("Network: upload over download", null),
	WIFI("Wi-Fi signal", Metric.WIFI),
	DISK_IO("Disk activity", Metric.DISK_IO),
	DISK_READ("Disk: read", Metric.DISK_READ),
	DISK_WRITE("Disk: write", Metric.DISK_WRITE),
	MIRROR_DISK("Disk: write over read", null),
	DISK_SPACE("Disk space used", Metric.DISK_SPACE),
	CPU_CLOCK("CPU clock speed", Metric.CPU_CLOCK),
	BATTERY("Battery charge", Metric.BATTERY),
	BATTERY_POWER("Battery power (watts)", Metric.BATTERY_POWER),
	GPU_DISCRETE("GPU: discrete (dGPU)", Metric.GPU_DISCRETE),
	GPU_INTEGRATED("GPU: integrated (iGPU)", Metric.GPU_INTEGRATED),
	GPU_SPLIT("GPU: dGPU over iGPU", null),
	GPU_VRAM("GPU: dGPU memory", Metric.GPU_VRAM),
	GPU_TEMP("GPU: dGPU temperature", Metric.GPU_TEMP),
	GPU_POWER("GPU: dGPU power (watts)", Metric.GPU_POWER),
	HITPOINTS("RuneLite: Hitpoints", Metric.HITPOINTS),
	PRAYER("RuneLite: Prayer", Metric.PRAYER),
	XP("RuneLite: XP to next level", Metric.XP),
	COMPACT("Compact: two readings", null),
	AUTO_ROTATE("Auto: rotate readings", null),
	AUTO_UNUSUAL("Auto: show what's unusual", null),
	CLOCK("Clock", null),
	OFF("Off", null);

	private final String label;
	private final Metric metric;

	Source(String label, Metric metric)
	{
		this.label = label;
		this.metric = metric;
	}

	/** The reading this source draws, or null for sources that draw their own picture (apps, compact, auto, the heatmap, the mirrored pairs, the GPU split, the clock) and off. */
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
