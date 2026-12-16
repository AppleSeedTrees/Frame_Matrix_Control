package com.appleseedtrees.framematrix;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.NetworkIF;
import oshi.hardware.Sensors;

/** Reads CPU, memory, temperature, fans and network with OSHI every {@link #SAMPLE_MS}, on its own thread. */
public final class OshiStats implements SystemStats, AutoCloseable
{
	private static final Logger log = Logger.getLogger(OshiStats.class.getName());
	static final long SAMPLE_MS = 500;
	/** Look for new network adapters this often (Wi-Fi coming up, a cable plugged in). */
	static final long NETWORK_RELIST_MS = 10_000;

	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "system-stats");
		t.setDaemon(true);
		return t;
	});
	private volatile Map<Metric, Reading> readings = new EnumMap<>(Metric.class);

	private HardwareAbstractionLayer hw;
	private CentralProcessor processor;
	private GlobalMemory ram;
	private Sensors sensors;
	private long[] lastTicks;
	private List<NetworkIF> networks;
	private long networksListedAt;
	private final Map<String, Long> lastBytes = new HashMap<>();
	private long lastSampleAt;
	private final Scales.Temperature temperature = new Scales.Temperature();
	private final Scales.Fan fan = new Scales.Fan();
	private final Scales.Network network = new Scales.Network();

	public void start()
	{
		timer.execute(() ->
		{
			try
			{
				hw = new SystemInfo().getHardware();
				processor = hw.getProcessor();
				ram = hw.getMemory();
				sensors = hw.getSensors();
				lastTicks = processor.getSystemCpuLoadTicks();
			}
			catch (Throwable t)
			{
				log.log(Level.WARNING, "Could not read system stats; the PC displays will stay empty", t);
			}
		});
		timer.scheduleWithFixedDelay(this::sample, SAMPLE_MS, SAMPLE_MS, TimeUnit.MILLISECONDS);
	}

	@Override
	public Reading read(Metric metric)
	{
		return readings.getOrDefault(metric, Reading.NONE);
	}

	private void sample()
	{
		if (hw == null)
		{
			return;
		}
		Map<Metric, Reading> next = new EnumMap<>(Metric.class);
		long now = System.currentTimeMillis();
		try
		{
			double cpu = processor.getSystemCpuLoadBetweenTicks(lastTicks);
			lastTicks = processor.getSystemCpuLoadTicks();
			next.put(Metric.CPU, percent(cpu, "CPU"));

			long total = ram.getTotal();
			double used = total <= 0 ? 0 : 1.0 - (double) ram.getAvailable() / total;
			next.put(Metric.MEMORY, percent(used, String.format("%.1f of %.1f GB used,",
				(total - ram.getAvailable()) / 1e9, total / 1e9)));
		}
		catch (RuntimeException e)
		{
			log.log(Level.FINE, "cpu/memory sample failed", e);
		}
		try
		{
			next.put(Metric.TEMPERATURE, temperature.update(sensors.getCpuTemperature()));
			next.put(Metric.FAN, fan.update(sensors.getFanSpeeds()));
		}
		catch (RuntimeException e)
		{
			log.log(Level.FINE, "sensor sample failed", e);
		}
		try
		{
			next.put(Metric.NETWORK, network.update(now, networkBitsPerSecond(now)));
		}
		catch (RuntimeException e)
		{
			log.log(Level.FINE, "network sample failed", e);
		}
		lastSampleAt = now;
		readings = next;
	}

	private static Reading percent(double fraction, String what)
	{
		int p = (int) Math.round(Math.max(0, Math.min(1, fraction)) * 100);
		return new Reading(fraction, p, what + " " + p + " %", true);
	}

	private static final java.nio.file.Path SYS_NET = java.nio.file.Paths.get("/sys/class/net");

	/** Bits per second received plus sent on every real adapter since the last sample. */
	private double networkBitsPerSecond(long now)
	{
		if (networks == null || now - networksListedAt >= NETWORK_RELIST_MS)
		{
			networks = hw.getNetworkIFs(false);
			networksListedAt = now;
		}
		long delta = 0;
		Map<String, Long> seen = new HashMap<>();
		for (NetworkIF nif : networks)
		{
			try
			{
				if (nif.queryNetworkInterface().isLoopback() || !LinuxStats.countAdapter(SYS_NET, nif.getName()))
				{
					continue;
				}
				nif.updateAttributes();
				long bytes = nif.getBytesRecv() + nif.getBytesSent();
				Long before = lastBytes.get(nif.getName());
				if (before != null && bytes >= before)
				{
					delta += bytes - before;
				}
				seen.put(nif.getName(), bytes);
			}
			catch (Exception e)
			{
				// Adapter went away mid-read; skip it this time.
			}
		}
		lastBytes.clear();
		lastBytes.putAll(seen);
		long dt = lastSampleAt == 0 ? 0 : now - lastSampleAt;
		return dt <= 0 ? 0 : delta * 8.0 * 1000 / dt;
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
