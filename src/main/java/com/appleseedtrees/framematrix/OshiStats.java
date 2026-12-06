package com.appleseedtrees.framematrix;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;

/** Reads CPU and memory use with OSHI once every {@link #SAMPLE_MS}, on its own thread. */
public final class OshiStats implements SystemStats, AutoCloseable
{
	private static final Logger log = Logger.getLogger(OshiStats.class.getName());
	static final long SAMPLE_MS = 500;

	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "system-stats");
		t.setDaemon(true);
		return t;
	});
	private volatile double cpu;
	private volatile double memory;
	private CentralProcessor processor;
	private GlobalMemory ram;
	private long[] lastTicks;

	public void start()
	{
		timer.execute(() ->
		{
			try
			{
				SystemInfo si = new SystemInfo();
				processor = si.getHardware().getProcessor();
				ram = si.getHardware().getMemory();
				lastTicks = processor.getSystemCpuLoadTicks();
			}
			catch (Throwable t)
			{
				log.log(Level.WARNING, "Could not read system stats; CPU and memory displays will stay empty", t);
			}
		});
		timer.scheduleWithFixedDelay(this::sample, SAMPLE_MS, SAMPLE_MS, TimeUnit.MILLISECONDS);
	}

	private void sample()
	{
		if (processor == null)
		{
			return;
		}
		try
		{
			cpu = clamp(processor.getSystemCpuLoadBetweenTicks(lastTicks));
			lastTicks = processor.getSystemCpuLoadTicks();
			long total = ram.getTotal();
			memory = total <= 0 ? 0 : clamp(1.0 - (double) ram.getAvailable() / total);
		}
		catch (RuntimeException e)
		{
			log.log(Level.FINE, "stats sample failed", e);
		}
	}

	private static double clamp(double v)
	{
		return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
	}

	@Override
	public double cpu()
	{
		return cpu;
	}

	@Override
	public double memory()
	{
		return memory;
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
