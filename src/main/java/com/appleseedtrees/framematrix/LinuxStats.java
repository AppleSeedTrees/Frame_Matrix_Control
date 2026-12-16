package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Readings that Linux keeps in plain text files under {@code /sys} and
 * {@code /proc}: the battery, download and upload, the Wi-Fi signal, disk
 * activity and space, and the CPU clock and power profile. None of these files
 * need root, and reading them wakes nothing.
 *
 * <p>On other systems the files are missing and every reading shows as "--".
 */
public final class LinuxStats implements SystemStats, AutoCloseable
{
	private static final Logger log = Logger.getLogger(LinuxStats.class.getName());

	static final long POLL_MS = 500;
	/** Battery watts that fill the bar: the Framework 16 charges at up to about 100 W. */
	static final double BATTERY_FULL_SCALE_W = 100;
	/** /proc/net/wireless reports link quality out of 70 on Intel Wi-Fi. */
	static final double WIFI_QUALITY_MAX = 70;
	static final int SECTOR_BYTES = 512;

	/** Reads one small text file. Tests pass a reader over a fake tree. */
	interface FileReader
	{
		String read(Path file) throws IOException;
	}

	private final Path sys;
	private final Path proc;
	private final FileReader reader;
	private final LongSupplier clock;
	/** Total and free bytes of the disk the home folder is on, or null; tests pass their own. */
	private final Supplier<long[]> diskSpace;
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "linux-stats");
		t.setDaemon(true);
		return t;
	});
	private volatile Map<Metric, Reading> readings = new EnumMap<>(Metric.class);
	/** Battery charge while running on battery, or -1 on mains power or with no battery. */
	private volatile int dischargingPercent = -1;

	private long lastAt;
	private long lastRx = -1;
	private long lastTx = -1;
	private long lastDisk = -1;
	private long lastRead = -1;
	private long lastWritten = -1;
	/** Busy and total jiffies per logical CPU at the last poll, from /proc/stat. */
	private long[] lastBusy = new long[0];
	private long[] lastTotal = new long[0];
	private volatile double[] coreLoads = new double[0];
	/** Room light from the ambient light sensor, in lux, or -1 with no sensor. */
	private volatile double lux = -1;
	private final Scales.Network down = new Scales.Network();
	private final Scales.Network up = new Scales.Network();
	private final Scales.Disk disk = new Scales.Disk();
	private final Scales.Disk diskRead = new Scales.Disk();
	private final Scales.Disk diskWrite = new Scales.Disk();

	public LinuxStats()
	{
		this(Paths.get("/sys"), Paths.get("/proc"), file -> Files.readString(file, StandardCharsets.US_ASCII),
			System::currentTimeMillis, LinuxStats::homeDisk);
	}

	LinuxStats(Path sys, Path proc, FileReader reader, LongSupplier clock, Supplier<long[]> diskSpace)
	{
		this.sys = sys;
		this.proc = proc;
		this.reader = reader;
		this.clock = clock;
		this.diskSpace = diskSpace;
	}

	/**
	 * Total and free bytes on the disk the home folder is on, or null. On Btrfs
	 * this is the kernel's estimate, which can be a little off when data and
	 * metadata use different RAID profiles; on a single-disk laptop it is close.
	 */
	private static long[] homeDisk()
	{
		try
		{
			java.nio.file.FileStore store = Files.getFileStore(Paths.get(System.getProperty("user.home")));
			return new long[]{store.getTotalSpace(), store.getUsableSpace()};
		}
		catch (IOException | RuntimeException e)
		{
			return null;
		}
	}

	public void start()
	{
		timer.scheduleWithFixedDelay(() ->
		{
			try
			{
				poll();
			}
			catch (RuntimeException e)
			{
				log.log(Level.WARNING, "Linux readings failed", e);
			}
		}, 0, POLL_MS, TimeUnit.MILLISECONDS);
	}

	@Override
	public Reading read(Metric metric)
	{
		Reading r = readings.get(metric);
		return r == null ? Reading.NONE : r;
	}

	/** Battery charge while the laptop runs on battery, or -1 when it is plugged in or has no battery. */
	public int dischargingPercent()
	{
		return dischargingPercent;
	}

	/**
	 * Load of each logical CPU (thread) since the last poll, 0..1, in the
	 * kernel's order (cpu0, cpu1, ...), or an empty array before the second poll
	 * or where {@code /proc/stat} is missing.
	 */
	public double[] coreLoads()
	{
		return coreLoads.clone();
	}

	/** Room light in lux from the ambient light sensor, or -1 where there is none. */
	public double lux()
	{
		return lux;
	}

	/** Take every reading once. Package-private for tests. */
	synchronized void poll()
	{
		long now = clock.getAsLong();
		long dt = lastAt == 0 ? 0 : now - lastAt;
		Map<Metric, Reading> next = new EnumMap<>(Metric.class);
		battery(next);
		network(next, now, dt);
		wifi(next);
		disk(next, now, dt);
		cpuClock(next);
		cores();
		lux = ambientLight();
		lastAt = now;
		readings = next;
	}

	// ---- battery -------------------------------------------------------------

	private void battery(Map<Metric, Reading> next)
	{
		Path bat = null;
		for (Path p : list(sys.resolve("class/power_supply"), "*"))
		{
			if ("Battery".equals(text(p.resolve("type"))) && !"Device".equals(text(p.resolve("scope"))))
			{
				bat = p;
				break;
			}
		}
		if (bat == null)
		{
			dischargingPercent = -1;
			next.put(Metric.BATTERY, Reading.unavailable("No battery found"));
			next.put(Metric.BATTERY_POWER, Reading.unavailable("No battery found"));
			return;
		}
		long capacity = number(bat.resolve("capacity"));
		String status = text(bat.resolve("status"));
		boolean charging = "Charging".equals(status);
		boolean discharging = "Discharging".equals(status);
		String state = charging ? "charging" : discharging ? "on battery" : "Full".equals(status) ? "full"
			: "plugged in, not charging";
		if (capacity < 0)
		{
			dischargingPercent = -1;
			next.put(Metric.BATTERY, Reading.unavailable("Battery: no charge reading"));
		}
		else
		{
			int pct = (int) Math.max(0, Math.min(100, capacity));
			dischargingPercent = discharging ? pct : -1;
			next.put(Metric.BATTERY, new Reading(pct / 100.0, pct, pct + " %, " + state, true));
		}
		// Watts: power_now where the battery reports it, else current x voltage (both in micro units).
		double watts;
		long power = number(bat.resolve("power_now"));
		if (power >= 0)
		{
			watts = power / 1e6;
		}
		else
		{
			long current = number(bat.resolve("current_now"));
			long voltage = number(bat.resolve("voltage_now"));
			watts = current < 0 || voltage < 0 ? Double.NaN : Math.abs(current) * (double) voltage / 1e12;
		}
		if (Double.isNaN(watts))
		{
			next.put(Metric.BATTERY_POWER, Reading.unavailable("Battery: no power reading"));
			return;
		}
		String flow = charging ? " charging the battery" : discharging ? " from the battery" : "";
		next.put(Metric.BATTERY_POWER, new Reading(watts / BATTERY_FULL_SCALE_W, (int) Math.round(watts),
			String.format("%.1f W%s", watts, flow), true));
	}

	// ---- network ---------------------------------------------------------------

	/**
	 * Download and upload from {@code /proc/net/dev}, counting only adapters with a
	 * real device behind them, so Docker, VM and VPN bridges don't count twice.
	 */
	private void network(Map<Metric, Reading> next, long now, double dt)
	{
		String dev = text(proc.resolve("net/dev"));
		if (dev == null)
		{
			next.put(Metric.NETWORK_DOWN, Reading.unavailable("No network readings"));
			next.put(Metric.NETWORK_UP, Reading.unavailable("No network readings"));
			return;
		}
		long rx = 0;
		long tx = 0;
		for (String line : dev.split("\n"))
		{
			int colon = line.indexOf(':');
			if (colon < 0)
			{
				continue;
			}
			String name = line.substring(0, colon).trim();
			if (!isPhysicalAdapter(name))
			{
				continue;
			}
			String[] f = line.substring(colon + 1).trim().split("\\s+");
			if (f.length < 9)
			{
				continue;
			}
			rx += parse(f[0]);
			tx += parse(f[8]);
		}
		double rxBps = rate(rx, lastRx, dt) * 8;
		double txBps = rate(tx, lastTx, dt) * 8;
		lastRx = rx;
		lastTx = tx;
		next.put(Metric.NETWORK_DOWN, labelled(down.update(now, rxBps), "Down"));
		next.put(Metric.NETWORK_UP, labelled(up.update(now, txBps), "Up"));
	}

	/** True for an adapter backed by hardware: it has {@code /sys/class/net/NAME/device}. */
	boolean isPhysicalAdapter(String name)
	{
		return !"lo".equals(name) && Files.isDirectory(sys.resolve("class/net"))
			&& countAdapter(sys.resolve("class/net"), name);
	}

	/**
	 * True for an adapter whose traffic should count. On Linux only adapters with
	 * a device behind them ({@code /sys/class/net/NAME/device}) count, because
	 * Docker, libvirt and veth bridges carry the same traffic again and would
	 * count it twice. Where {@code sysNet} doesn't exist (Windows), every adapter
	 * counts. {@link OshiStats} uses this for the combined network reading.
	 */
	static boolean countAdapter(Path sysNet, String name)
	{
		if (!Files.isDirectory(sysNet))
		{
			return true;
		}
		return !name.isEmpty() && !name.contains("/") && !name.contains("..")
			&& Files.exists(sysNet.resolve(name).resolve("device"));
	}

	private static Reading labelled(Reading r, String label)
	{
		return new Reading(r.fraction, r.digits, label + " " + r.text, r.available);
	}

	/** Signal of the first Wi-Fi adapter with a link, from {@code /proc/net/wireless}. */
	private void wifi(Map<Metric, Reading> next)
	{
		String wireless = text(proc.resolve("net/wireless"));
		if (wireless != null)
		{
			for (String line : wireless.split("\n"))
			{
				int colon = line.indexOf(':');
				if (colon < 0 || line.contains("|"))
				{
					continue;
				}
				String[] f = line.substring(colon + 1).trim().split("\\s+");
				if (f.length < 3)
				{
					continue;
				}
				try
				{
					double quality = Double.parseDouble(f[1].replace(".", ""));
					double dbm = Double.parseDouble(f[2].replace(".", ""));
					double fraction = Math.max(0, Math.min(1, quality / WIFI_QUALITY_MAX));
					int pct = (int) Math.round(fraction * 100);
					next.put(Metric.WIFI, new Reading(fraction, pct, String.format("%s: %d %% (%.0f dBm)",
						line.substring(0, colon).trim(), pct, dbm), true));
					return;
				}
				catch (NumberFormatException e)
				{
					// a line we don't understand; try the next adapter
				}
			}
		}
		next.put(Metric.WIFI, Reading.unavailable("No Wi-Fi link"));
	}

	// ---- disk ------------------------------------------------------------------

	private void disk(Map<Metric, Reading> next, long now, double dt)
	{
		String stats = text(proc.resolve("diskstats"));
		if (stats == null)
		{
			next.put(Metric.DISK_IO, Reading.unavailable("No disk readings"));
			next.put(Metric.DISK_READ, Reading.unavailable("No disk readings"));
			next.put(Metric.DISK_WRITE, Reading.unavailable("No disk readings"));
		}
		else
		{
			long read = 0;
			long written = 0;
			for (String line : stats.split("\n"))
			{
				String[] f = line.trim().split("\\s+");
				// major minor name reads merged sectors-read ms writes merged sectors-written ...
				if (f.length < 10 || !isPhysicalDisk(f[2]))
				{
					continue;
				}
				read += parse(f[5]);
				written += parse(f[9]);
			}
			long bytes = (read + written) * SECTOR_BYTES;
			double bps = rate(bytes, lastDisk, dt);
			lastDisk = bytes;
			next.put(Metric.DISK_IO, disk.update(now, bps));
			double readBps = rate(read * SECTOR_BYTES, lastRead, dt);
			double writeBps = rate(written * SECTOR_BYTES, lastWritten, dt);
			lastRead = read * SECTOR_BYTES;
			lastWritten = written * SECTOR_BYTES;
			next.put(Metric.DISK_READ, labelled(diskRead.update(now, readBps), "Read"));
			next.put(Metric.DISK_WRITE, labelled(diskWrite.update(now, writeBps), "Write"));
		}
		long[] space = diskSpace.get();
		long total = space == null ? -1 : space[0];
		long free = space == null ? -1 : space[1];
		if (total <= 0 || free < 0)
		{
			next.put(Metric.DISK_SPACE, Reading.unavailable("No disk space reading"));
		}
		else
		{
			double used = 1 - free / (double) total;
			int pct = (int) Math.round(used * 100);
			next.put(Metric.DISK_SPACE, new Reading(used, pct, String.format("%s free of %s (%d %% used)",
				Scales.Disk.size(free), Scales.Disk.size(total), pct), true));
		}
	}

	/** A whole physical disk such as nvme0n1 or sda: listed in /sys/block with a device behind it. */
	boolean isPhysicalDisk(String name)
	{
		return !name.isEmpty() && !name.contains("/")
			&& Files.exists(sys.resolve("block").resolve(name).resolve("device"));
	}

	// ---- per-core load -----------------------------------------------------------

	/**
	 * Per-thread load from the {@code cpuN} lines of {@code /proc/stat}: the
	 * share of the time since the last poll that each CPU was not idle.
	 */
	private void cores()
	{
		String stat = text(proc.resolve("stat"));
		if (stat == null)
		{
			coreLoads = new double[0];
			return;
		}
		List<long[]> found = new ArrayList<>();
		for (String line : stat.split("\n"))
		{
			String[] f = line.trim().split("\\s+");
			// cpuN user nice system idle iowait irq softirq steal ...; the plain "cpu" line is the total.
			if (f.length < 5 || !f[0].startsWith("cpu") || f[0].length() == 3)
			{
				continue;
			}
			long total = 0;
			for (int i = 1; i < Math.min(f.length, 9); i++)
			{
				total += parse(f[i]);
			}
			long idle = parse(f[4]) + (f.length > 5 ? parse(f[5]) : 0);
			found.add(new long[]{total - idle, total});
		}
		int n = found.size();
		long[] busy = new long[n];
		long[] total = new long[n];
		double[] loads = new double[n];
		boolean comparable = lastTotal.length == n;
		for (int i = 0; i < n; i++)
		{
			busy[i] = found.get(i)[0];
			total[i] = found.get(i)[1];
			if (comparable)
			{
				long dt = total[i] - lastTotal[i];
				long db = busy[i] - lastBusy[i];
				loads[i] = dt <= 0 ? 0 : Math.max(0, Math.min(1, db / (double) dt));
			}
		}
		lastBusy = busy;
		lastTotal = total;
		coreLoads = comparable ? loads : new double[0];
	}

	// ---- ambient light -----------------------------------------------------------

	/**
	 * The first illuminance sensor under {@code /sys/bus/iio/devices}: its
	 * {@code in_illuminance_input} in lux, or {@code in_illuminance_raw} with its
	 * offset and scale. The Framework 16's sensor sits above the screen.
	 */
	private double ambientLight()
	{
		Path devices = sys.resolve("bus/iio/devices");
		if (!Files.isDirectory(devices))
		{
			return -1;
		}
		List<Path> found = new ArrayList<>();
		// Linux names them iio:device0 and so on; any entry without an
		// illuminance file (such as a trigger) is skipped below.
		try (DirectoryStream<Path> dirs = Files.newDirectoryStream(devices))
		{
			dirs.forEach(found::add);
		}
		catch (IOException | RuntimeException e)
		{
			return -1;
		}
		found.sort(null);
		for (Path dev : found)
		{
			double input = decimal(dev.resolve("in_illuminance_input"));
			if (input >= 0)
			{
				return input;
			}
			double raw = decimal(dev.resolve("in_illuminance_raw"));
			if (raw >= 0)
			{
				double scale = decimal(dev.resolve("in_illuminance_scale"));
				double offset = decimal(dev.resolve("in_illuminance_offset"));
				return Math.max(0, (raw + Math.max(0, offset)) * (scale > 0 ? scale : 1));
			}
		}
		return -1;
	}

	private double decimal(Path file)
	{
		String s = text(file);
		if (s == null)
		{
			return -1;
		}
		try
		{
			return Double.parseDouble(s);
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	// ---- CPU clock -------------------------------------------------------------

	private void cpuClock(Map<Metric, Reading> next)
	{
		long sum = 0;
		long fastest = 0;
		long max = 0;
		int n = 0;
		for (Path cpu : list(sys.resolve("devices/system/cpu"), "cpu[0-9]*"))
		{
			long cur = number(cpu.resolve("cpufreq/scaling_cur_freq"));
			if (cur <= 0)
			{
				continue;
			}
			sum += cur;
			fastest = Math.max(fastest, cur);
			max = Math.max(max, number(cpu.resolve("cpufreq/cpuinfo_max_freq")));
			n++;
		}
		String profile = profileName(text(sys.resolve("firmware/acpi/platform_profile")));
		if (n == 0)
		{
			next.put(Metric.CPU_CLOCK, Reading.unavailable("No CPU clock reading"
				+ (profile == null ? "" : ", " + profile)));
			return;
		}
		double avgKhz = sum / (double) n;
		double fraction = max > 0 ? avgKhz / max : 0;
		int hundredsMhz = (int) Math.round(avgKhz / 100_000);
		next.put(Metric.CPU_CLOCK, new Reading(fraction, hundredsMhz, String.format(
			"average %.1f GHz, fastest core %.1f GHz%s", avgKhz / 1e6, fastest / 1e6,
			profile == null ? "" : ", " + profile), true));
	}

	/**
	 * The power profile in KDE's words. power-profiles-daemon sets the firmware's
	 * platform profile, so this file follows the battery menu's choice.
	 */
	static String profileName(String platformProfile)
	{
		if (platformProfile == null)
		{
			return null;
		}
		switch (platformProfile)
		{
			case "low-power":
			case "quiet":
				return "power save";
			case "balanced":
				return "balanced";
			case "performance":
				return "performance";
			default:
				return platformProfile;
		}
	}

	// ---- helpers -----------------------------------------------------------------

	private static double rate(long value, long before, double dtMs)
	{
		if (before < 0 || dtMs <= 0 || value < before)
		{
			return 0;
		}
		return (value - before) * 1000.0 / dtMs;
	}

	private static long parse(String s)
	{
		try
		{
			return Long.parseLong(s);
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	private String text(Path file)
	{
		try
		{
			return reader.read(file).trim();
		}
		catch (IOException | RuntimeException e)
		{
			return null;
		}
	}

	private long number(Path file)
	{
		String s = text(file);
		if (s == null)
		{
			return -1;
		}
		try
		{
			return Long.parseLong(s);
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	private static List<Path> list(Path dir, String glob)
	{
		List<Path> out = new ArrayList<>();
		if (!Files.isDirectory(dir))
		{
			return out;
		}
		try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, glob))
		{
			s.forEach(out::add);
		}
		catch (IOException e)
		{
			return out;
		}
		out.sort((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString()));
		return out;
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
