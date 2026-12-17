package com.appleseedtrees.framematrix;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How busy each graphics card is on Windows, for the dGPU and iGPU readings.
 *
 * <p>A small PowerShell script (see {@link PowerShellReader}) prints one line a
 * second. For each graphics card it gives:
 * <ul>
 *   <li>its 3D load in percent, from Windows' "GPU Engine" counters (the numbers
 *   Task Manager shows), or -1 when no program is using the card at all;</li>
 *   <li>its own video memory in MB, from the list DirectX keeps in the registry,
 *   or -1 if that isn't there;</li>
 *   <li>1 if the desktop itself (dwm.exe) draws with it, else 0.</li>
 * </ul>
 * The card with less video memory is the iGPU (the Framework 16's Radeon 780M
 * shares system memory and reports 512 MB; the RX 7700S has 8 GB). If the memory
 * sizes are missing, the card the desktop draws with is taken as the iGPU.
 * Reading these counters doesn't wake a sleeping card.
 *
 * <p>Memory use, temperature and power of the dGPU are read on Linux only for now.
 */
final class WindowsGpu implements SystemStats, AutoCloseable
{
	static final String NONE = "none";
	static final String IDLE = "dGPU idle (no program is using it)";
	static final String LINUX_ONLY = "Linux only for now";

	static final String SCRIPT = String.join("\n",
		"$ErrorActionPreference = 'SilentlyContinue'",
		"function Luid($v) { $n = [int64]$v; ('0x{0:X8}_0x{1:X8}' -f (($n -shr 32) -band 0xFFFFFFFF), ($n -band 0xFFFFFFFF)).ToLower() }",
		"while ($true) {",
		"  $memory = @{}",
		"  foreach ($a in Get-ItemProperty 'HKLM:\\SOFTWARE\\Microsoft\\DirectX\\*') {",
		"    if ($a.AdapterLuid -and $a.VendorId -ne 0x1414) { $memory[(Luid $a.AdapterLuid)] = [int64]($a.DedicatedVideoMemory / 1MB) }",
		"  }",
		"  $cards = @{}",
		"  foreach ($m in Get-CimInstance Win32_PerfFormattedData_GPUPerformanceCounters_GPUAdapterMemory) {",
		"    if ($m.Name -match 'luid_(0x[0-9a-f]+_0x[0-9a-f]+)') { $cards[$Matches[1].ToLower()] = -1 }",
		"  }",
		"  $desktop = @{}",
		"  foreach ($p in Get-Process -Name dwm) { $desktop['pid_' + $p.Id + '_'] = 1 }",
		"  $shows = @{}",
		"  foreach ($e in Get-CimInstance Win32_PerfFormattedData_GPUPerformanceCounters_GPUEngine) {",
		"    if ($e.Name -match '^(pid_\\d+_)luid_(0x[0-9a-f]+_0x[0-9a-f]+)_.*engtype_3D$') {",
		"      $l = $Matches[2].ToLower()",
		"      $cards[$l] = [math]::Max(0, [int]$cards[$l]) + [int]$e.UtilizationPercentage",
		"      if ($desktop.ContainsKey($Matches[1])) { $shows[$l] = 1 }",
		"    }",
		"  }",
		"  $parts = foreach ($k in $cards.Keys) {",
		"    $mb = -1; if ($memory.ContainsKey($k)) { $mb = $memory[$k] }",
		"    '{0}={1}={2}={3}' -f $k, $cards[$k], $mb, [int]$shows.ContainsKey($k)",
		"  }",
		"  if ($parts) { [Console]::WriteLine(($parts -join ';')) } else { [Console]::WriteLine('" + NONE + "') }",
		"  Start-Sleep -Seconds 1",
		"}");

	/** One graphics card from a printed line. */
	static final class Card
	{
		final String luid;
		/** 3D load in percent, or -1 when nothing uses the card. */
		final int busy;
		/** Its own video memory in MB, or -1 if not known. */
		final long memoryMb;
		final boolean desktop;

		Card(String luid, int busy, long memoryMb, boolean desktop)
		{
			this.luid = luid;
			this.busy = busy;
			this.memoryMb = memoryMb;
			this.desktop = desktop;
		}
	}

	private volatile Map<Metric, Reading> readings = parse(NONE);
	private final PowerShellReader reader = new PowerShellReader("windows-gpu", SCRIPT,
		line -> readings = parse(line), () -> readings = parse(NONE));

	@Override
	public Reading read(Metric metric)
	{
		return readings.getOrDefault(metric, Reading.NONE);
	}

	void start()
	{
		reader.start();
	}

	@Override
	public void close()
	{
		reader.close();
	}

	/** The PowerShell command that prints the cards. */
	static List<String> command()
	{
		return PowerShellReader.command(SCRIPT);
	}

	/** The cards in one printed line; lines that don't parse are skipped. */
	static List<Card> cards(String line)
	{
		List<Card> out = new ArrayList<>();
		if (line == null)
		{
			return out;
		}
		for (String part : line.trim().split(";"))
		{
			String[] f = part.trim().split("=");
			if (f.length != 4)
			{
				continue;
			}
			try
			{
				out.add(new Card(f[0], Integer.parseInt(f[1].trim()), Long.parseLong(f[2].trim()), "1".equals(f[3].trim())));
			}
			catch (NumberFormatException e)
			{
				// skip this card
			}
		}
		return out;
	}

	/** The GPU readings for one printed line. */
	static Map<Metric, Reading> parse(String line)
	{
		Map<Metric, Reading> out = new EnumMap<>(Metric.class);
		out.put(Metric.GPU_VRAM, Reading.unavailable("dGPU memory: " + LINUX_ONLY));
		out.put(Metric.GPU_TEMP, Reading.unavailable("dGPU temperature: " + LINUX_ONLY));
		out.put(Metric.GPU_POWER, Reading.unavailable("dGPU power: " + LINUX_ONLY));
		List<Card> cards = cards(line);
		if (cards.isEmpty())
		{
			out.put(Metric.GPU_DISCRETE, Reading.unavailable("No GPU readings on this computer"));
			out.put(Metric.GPU_INTEGRATED, Reading.unavailable("No GPU readings on this computer"));
			return out;
		}
		// Cards DirectX knows the memory of; others (such as Windows' software renderer) only if none is known.
		List<Card> known = new ArrayList<>();
		for (Card c : cards)
		{
			if (c.memoryMb >= 0)
			{
				known.add(c);
			}
		}
		List<Card> pool = known.isEmpty() ? cards : known;
		Card integrated = integrated(pool, !known.isEmpty());
		Card discrete = null;
		for (Card c : pool)
		{
			if (c != integrated && (discrete == null || c.memoryMb > discrete.memoryMb
				|| (c.memoryMb == discrete.memoryMb && c.busy > discrete.busy)))
			{
				discrete = c;
			}
		}
		out.put(Metric.GPU_INTEGRATED, percent(Math.max(0, integrated.busy), "iGPU"));
		if (discrete == null)
		{
			out.put(Metric.GPU_DISCRETE, Reading.unavailable("No discrete GPU found"));
		}
		else if (discrete.busy < 0)
		{
			out.put(Metric.GPU_DISCRETE, Reading.asleep(IDLE));
		}
		else
		{
			out.put(Metric.GPU_DISCRETE, percent(discrete.busy, "dGPU"));
		}
		return out;
	}

	/** The iGPU: the card with the least video memory, or else the one the desktop draws with. */
	private static Card integrated(List<Card> cards, boolean memoryKnown)
	{
		Card best = null;
		for (Card c : cards)
		{
			if (best == null)
			{
				best = c;
			}
			else if (memoryKnown ? c.memoryMb < best.memoryMb : c.desktop && !best.desktop)
			{
				best = c;
			}
		}
		return best;
	}

	private static Reading percent(int value, String label)
	{
		int v = Math.max(0, Math.min(100, value));
		return new Reading(v / 100.0, v, label + " " + v + " % busy", true);
	}
}
