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
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * How busy each graphics card is, read from the amdgpu driver's files in Linux
 * sysfs ({@code /sys/class/drm/cardN/device}).
 *
 * <p>The Framework 16 has two AMD GPUs: the Radeon 780M built into the processor
 * (it drives the laptop screen and is always on) and, with the graphics module,
 * a Radeon RX 7700S that Linux powers down when nothing uses it. Reading the
 * discrete card must never wake it or keep it awake, so for that card:
 * <ol>
 *   <li>{@code power/runtime_status} is read first. It comes from the kernel's
 *   power management, not the card, so reading it never touches the card. If it
 *   says the card is suspended, nothing else is read.</li>
 *   <li>Only when the card is awake is {@code gpu_busy_percent} read.</li>
 *   <li>When the card is awake but idle, it is left alone for longer than its
 *   autosuspend delay, so that the reads themselves can never hold it awake.</li>
 * </ol>
 *
 * <p>With no amdgpu cards both readings are unavailable. Windows uses {@link WindowsGpu} instead.
 */
public final class GpuStats implements SystemStats, AutoCloseable
{
	private static final Logger log = Logger.getLogger(GpuStats.class.getName());

	static final Path DEFAULT_ROOT = Paths.get("/sys/class/drm");
	static final long POLL_MS = 500;
	/** Below this the discrete card counts as idle and is left alone so it can sleep. */
	static final int IDLE_PERCENT = 3;
	/** Linux's usual autosuspend delay for amdgpu, used when the card does not say. */
	static final long DEFAULT_AUTOSUSPEND_MS = 5000;
	static final int AMD_VENDOR = 0x1002;

	/** Reads one small sysfs file. Tests pass a reader that records what was read. */
	interface FileReader
	{
		String read(Path file) throws IOException;
	}

	/** One graphics card found in sysfs. */
	static final class Card
	{
		final String name;
		final Path device;
		final String pciAddress;
		final int deviceId;
		final boolean discrete;
		final long autosuspendMs;
		/** For the discrete card: no busy reads before this time (ms), so an idle card can sleep. */
		long quietUntil;
		int lastPercent;
		/** The discrete card's memory, temperature and power from the last time it was read. */
		Map<Metric, Reading> lastExtras;

		Card(String name, Path device, String pciAddress, int deviceId, boolean discrete, long autosuspendMs)
		{
			this.name = name;
			this.device = device;
			this.pciAddress = pciAddress;
			this.deviceId = deviceId;
			this.discrete = discrete;
			this.autosuspendMs = autosuspendMs;
		}

		@Override
		public String toString()
		{
			return String.format("%s (%s, PCI %s, device 0x%04x)", name, discrete ? "dGPU" : "iGPU", pciAddress,
				deviceId);
		}
	}

	private final Path root;
	private final FileReader reader;
	private final LongSupplier clock;
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "gpu-stats");
		t.setDaemon(true);
		return t;
	});
	private List<Card> cards;
	private volatile Map<Metric, Reading> readings = new EnumMap<>(Metric.class);

	public GpuStats()
	{
		this(DEFAULT_ROOT, file -> Files.readString(file, StandardCharsets.US_ASCII), System::currentTimeMillis);
	}

	GpuStats(Path root, FileReader reader, LongSupplier clock)
	{
		this.root = root;
		this.reader = reader;
		this.clock = clock;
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
				log.log(Level.WARNING, "GPU reading failed", e);
			}
		}, 0, POLL_MS, TimeUnit.MILLISECONDS);
	}

	@Override
	public Reading read(Metric metric)
	{
		Reading r = readings.get(metric);
		return r == null ? Reading.NONE : r;
	}

	/** The cards found, for {@code --sensors}. */
	synchronized List<Card> cards()
	{
		if (cards == null)
		{
			cards = scan();
		}
		return cards;
	}

	/** Read both cards once. Package-private for tests. */
	synchronized void poll()
	{
		Card discrete = null;
		Card integrated = null;
		for (Card c : cards())
		{
			if (c.discrete && discrete == null)
			{
				discrete = c;
			}
			else if (!c.discrete && integrated == null)
			{
				integrated = c;
			}
		}
		Map<Metric, Reading> next = new EnumMap<>(Metric.class);
		if (discrete == null)
		{
			for (Metric m : DISCRETE_METRICS)
			{
				next.put(m, Reading.unavailable("No discrete GPU found"));
			}
		}
		else
		{
			readDiscrete(discrete, next);
		}
		next.put(Metric.GPU_INTEGRATED, integrated == null ? Reading.unavailable("No integrated GPU found")
			: readBusy(integrated, "iGPU"));
		readings = next;
	}

	/** Readings that come from the discrete card, all read (or not) together. */
	static final Metric[] DISCRETE_METRICS = {Metric.GPU_DISCRETE, Metric.GPU_VRAM, Metric.GPU_TEMP, Metric.GPU_POWER};
	/** The RX 7700S draws up to about 100 W. */
	static final double POWER_FULL_SCALE_W = 100;
	/** Temperature bars run from a cool card to a hot one. */
	static final double TEMP_COOL = 30;
	static final double TEMP_HOT = 100;
	static final String ASLEEP = "dGPU asleep (powered down to save battery)";

	private void readDiscrete(Card card, Map<Metric, Reading> next)
	{
		String status = readOrNull(card.device.resolve("power/runtime_status"));
		// "suspended" or "suspending": asleep, and nothing else is read.
		// "unsupported" means the kernel never powers it down, so it is always safe to read.
		if (status == null || status.startsWith("suspend"))
		{
			asleep(card, next);
			return;
		}
		long now = clock.getAsLong();
		if (now < card.quietUntil)
		{
			next.put(Metric.GPU_DISCRETE, percent(card.lastPercent, "dGPU"));
			if (card.lastExtras != null)
			{
				next.putAll(card.lastExtras);
			}
			return;
		}
		Reading r = readBusy(card, "dGPU");
		if (r.asleep)
		{
			asleep(card, next);
			return;
		}
		next.put(Metric.GPU_DISCRETE, r);
		// Read the rest only now, while the card is known to be awake.
		card.lastExtras = readExtras(card);
		next.putAll(card.lastExtras);
		if (r.available && card.lastPercent < IDLE_PERCENT)
		{
			// Idle: give the card time to go to sleep before reading it again.
			card.quietUntil = now + card.autosuspendMs + 1000;
		}
	}

	private static void asleep(Card card, Map<Metric, Reading> next)
	{
		card.lastPercent = 0;
		card.lastExtras = null;
		for (Metric m : DISCRETE_METRICS)
		{
			next.put(m, Reading.asleep(ASLEEP));
		}
	}

	/** Memory, temperature and power of an awake card. */
	private Map<Metric, Reading> readExtras(Card card)
	{
		Map<Metric, Reading> out = new EnumMap<>(Metric.class);
		long used = longOrMinus(card.device.resolve("mem_info_vram_used"));
		long total = longOrMinus(card.device.resolve("mem_info_vram_total"));
		if (used >= 0 && total > 0)
		{
			double f = used / (double) total;
			int pct = (int) Math.round(f * 100);
			out.put(Metric.GPU_VRAM, new Reading(f, pct, String.format("dGPU memory %.1f of %.1f GB (%d %%)",
				used / 1e9, total / 1e9, pct), true));
		}
		else
		{
			out.put(Metric.GPU_VRAM, Reading.unavailable("dGPU memory: no reading"));
		}
		Path hwmon = hwmon(card.device);
		long edge = hwmon == null ? -1 : longOrMinus(hwmon.resolve("temp1_input"));
		long junction = hwmon == null ? -1 : longOrMinus(hwmon.resolve("temp2_input"));
		if (edge > 0)
		{
			int c = (int) Math.round(edge / 1000.0);
			String text = "dGPU " + c + " °C" + (junction > 0 ? " (hotspot " + Math.round(junction / 1000.0) + " °C)" : "");
			out.put(Metric.GPU_TEMP, new Reading((c - TEMP_COOL) / (TEMP_HOT - TEMP_COOL), c, text, true));
		}
		else
		{
			out.put(Metric.GPU_TEMP, Reading.unavailable("dGPU temperature: no reading"));
		}
		long micro = hwmon == null ? -1 : longOrMinus(hwmon.resolve("power1_average"));
		if (micro < 0 && hwmon != null)
		{
			micro = longOrMinus(hwmon.resolve("power1_input"));
		}
		if (micro >= 0)
		{
			double w = micro / 1e6;
			out.put(Metric.GPU_POWER, new Reading(w / POWER_FULL_SCALE_W, (int) Math.round(w),
				String.format("dGPU %.1f W", w), true));
		}
		else
		{
			out.put(Metric.GPU_POWER, Reading.unavailable("dGPU power: no reading"));
		}
		return out;
	}

	/** The card's hwmon folder, such as device/hwmon/hwmon5, or null. */
	private static Path hwmon(Path device)
	{
		try (DirectoryStream<Path> dir = Files.newDirectoryStream(device.resolve("hwmon"), "hwmon*"))
		{
			for (Path p : dir)
			{
				return p;
			}
		}
		catch (IOException | RuntimeException e)
		{
			// no hwmon folder
		}
		return null;
	}

	private long longOrMinus(Path file)
	{
		String s = readOrNull(file);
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

	private Reading readBusy(Card card, String label)
	{
		String busy = readOrNull(card.device.resolve("gpu_busy_percent"));
		if (busy == null)
		{
			// Newer kernels refuse the read (EPERM) if the card fell asleep a moment ago.
			card.lastPercent = 0;
			return card.discrete ? Reading.asleep(ASLEEP)
				: Reading.unavailable(label + ": no reading");
		}
		try
		{
			card.lastPercent = Math.max(0, Math.min(100, Integer.parseInt(busy.trim())));
		}
		catch (NumberFormatException e)
		{
			return Reading.unavailable(label + ": no reading");
		}
		return percent(card.lastPercent, label);
	}

	private static Reading percent(int value, String label)
	{
		return new Reading(value / 100.0, value, label + " " + value + " % busy", true);
	}

	private String readOrNull(Path file)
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

	/**
	 * Find the AMD cards and tell them apart. A card whose PCI device ID is known
	 * is sorted by that; otherwise the card that started the screen at boot
	 * ({@code boot_vga} = 1) is the integrated one.
	 */
	List<Card> scan()
	{
		List<Card> found = new ArrayList<>();
		if (!Files.isDirectory(root))
		{
			return found;
		}
		List<Path> entries = new ArrayList<>();
		try (DirectoryStream<Path> dir = Files.newDirectoryStream(root, "card[0-9]*"))
		{
			dir.forEach(entries::add);
		}
		catch (IOException e)
		{
			return found;
		}
		entries.sort((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString()));
		for (Path entry : entries)
		{
			String name = entry.getFileName().toString();
			if (name.contains("-"))
			{
				continue; // a connector such as card1-eDP-1, not a card
			}
			Path device = entry.resolve("device");
			if (hex(device.resolve("vendor")) != AMD_VENDOR || !Files.exists(device.resolve("gpu_busy_percent")))
			{
				continue;
			}
			int id = hex(device.resolve("device"));
			boolean discrete;
			if (KnownGpus.isIntegrated(id))
			{
				discrete = false;
			}
			else if (KnownGpus.isDiscrete(id))
			{
				discrete = true;
			}
			else
			{
				discrete = !"1".equals(readOrNull(device.resolve("boot_vga")));
			}
			long delay = DEFAULT_AUTOSUSPEND_MS;
			String d = readOrNull(device.resolve("power/autosuspend_delay_ms"));
			if (d != null)
			{
				try
				{
					long v = Long.parseLong(d);
					if (v > 0)
					{
						delay = v;
					}
				}
				catch (NumberFormatException e)
				{
					// keep the default
				}
			}
			found.add(new Card(name, device, pciAddress(device), id, discrete, delay));
		}
		return found;
	}

	private static String pciAddress(Path device)
	{
		try
		{
			return device.toRealPath().getFileName().toString();
		}
		catch (IOException e)
		{
			return "?";
		}
	}

	private int hex(Path file)
	{
		String s = readOrNull(file);
		if (s == null)
		{
			return -1;
		}
		try
		{
			return Integer.decode(s);
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	/** PCI device IDs of the Framework 16's AMD graphics. */
	static final class KnownGpus
	{
		private KnownGpus()
		{
		}

		/** Radeon 780M / 760M (Phoenix) and the 880M / 890M (Strix Point) built into the processor. */
		static boolean isIntegrated(int id)
		{
			return id == 0x15bf || id == 0x15c8 || id == 0x150e;
		}

		/** Radeon RX 7700S / 7600S (Navi 33), the Framework 16 graphics module. */
		static boolean isDiscrete(int id)
		{
			return id == 0x7480;
		}
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
