package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns the modules. All serial I/O runs on one thread, so frames, keepalives
 * and rescans never interleave on the wire.
 */
public final class DisplayManager implements AutoCloseable
{
	private static final Logger log = Logger.getLogger(DisplayManager.class.getName());

	/** Resend the current frame this often, so the firmware's 60 s idle sleep never kicks in. */
	static final long KEEPALIVE_MS = 20_000;
	/** With no frame for this long, put the modules to sleep. */
	static final long IDLE_SLEEP_MS = 30_000;
	/** Look for modules again this often while one is missing. */
	static final long RESCAN_MS = 5_000;

	/** Opens the modules found, skipping the ports given, which are already open. */
	private final Function<Set<String>, List<MatrixDevice>> discover;
	private final SideMap sideMap;
	private final ScheduledExecutorService io = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "led-matrix-io");
		t.setDaemon(true);
		return t;
	});

	private final Map<Side, MatrixDevice> devices = new EnumMap<>(Side.class);
	private final AtomicReference<Frame> pending = new AtomicReference<>();
	/** Port of each connected side, for the window. Replaced whole on the I/O thread. */
	private volatile Map<Side, String> ports = new EnumMap<>(Side.class);
	private Frame current;
	private Shading shading = Shading.defaults();
	/** The Contrast slider, 0..100; set from any thread, applied on the I/O thread. */
	private volatile int contrast;
	private int shadingContrast;
	private long lastFrameAt;
	/** When each side last had a frame written to it, for the keepalive. */
	private final Map<Side, Long> lastWriteAt = new EnumMap<>(Side.class);
	/** Clock, replaceable in tests. */
	LongSupplier clock = System::currentTimeMillis;
	private boolean sleeping = true;
	private long lastScanAt;

	public DisplayManager(Supplier<List<MatrixDevice>> discover, SideMap sideMap)
	{
		this(sideMap, skip -> discover.get());
	}

	/**
	 * @param discover opens the modules it finds, except on the ports it is given:
	 *                 those are already open here, and on Windows a second open fails
	 */
	public DisplayManager(SideMap sideMap, Function<Set<String>, List<MatrixDevice>> discover)
	{
		this.discover = discover;
		this.sideMap = sideMap;
	}

	public void start()
	{
		io.execute(this::rescan);
		io.scheduleWithFixedDelay(this::tick, 1, 1, TimeUnit.SECONDS);
	}

	/**
	 * Queue a frame to show. If the modules are still busy with an earlier one,
	 * the newer frame replaces it, so a slow USB link never builds up a backlog.
	 */
	public void submit(Frame frame)
	{
		if (pending.getAndSet(frame) == null)
		{
			io.execute(() ->
			{
				Frame next = pending.getAndSet(null);
				if (next != null)
				{
					apply(next);
				}
			});
		}
	}

	/** Nothing to show: sleep now. */
	public void clear()
	{
		io.execute(() ->
		{
			pending.set(null);
			current = null;
			sleepAll();
		});
	}

	/** Snapshot for GET /status. Waits briefly for the I/O thread. */
	public List<String[]> status()
	{
		try
		{
			return io.submit(() ->
			{
				List<String[]> out = new ArrayList<>();
				for (Map.Entry<Side, MatrixDevice> e : devices.entrySet())
				{
					out.add(new String[]{e.getKey().label(), e.getValue().portName(), e.getValue().serialNumber()});
				}
				return out;
			}).get(2, TimeUnit.SECONDS);
		}
		catch (Exception e)
		{
			return new ArrayList<>();
		}
	}

	/** Port name of each connected module, by side. Safe to call from any thread. */
	public Map<Side, String> ports()
	{
		return ports;
	}

	/** Swap which module is left and which is right, and remember it. */
	public void swapSides()
	{
		io.execute(() ->
		{
			if (devices.isEmpty())
			{
				return;
			}
			List<MatrixDevice> all = new ArrayList<>(devices.values());
			try
			{
				sideMap.saveSwapped(new EnumMap<>(devices));
			}
			catch (IOException e)
			{
				log.log(Level.WARNING, "Could not save the swapped sides", e);
			}
			Map<Side, MatrixDevice> assigned = sideMap.assign(all);
			devices.clear();
			devices.putAll(assigned);
			publishPorts();
			if (!sleeping)
			{
				draw(true);
			}
		});
	}

	/** The Contrast slider, 0..100. Takes effect with the next frame. */
	public void setContrast(int value)
	{
		contrast = Math.max(0, Math.min(100, value));
	}

	/** The shading the modules use now, for tests. */
	Shading shading()
	{
		return shading;
	}

	public boolean isSleeping()
	{
		return sleeping;
	}

	// ---- I/O thread only below -------------------------------------------------

	void apply(Frame frame)
	{
		long now = clock.getAsLong();
		lastFrameAt = now;
		current = frame;
		int peak = frame.peak() > 0 ? frame.peak() : shading.peak();
		int c = contrast;
		if (peak != shading.peak() || c != shadingContrast)
		{
			shading = Shading.forContrast(peak, c);
			shadingContrast = c;
		}
		boolean woke = sleeping;
		sleeping = false;
		draw(woke);
	}

	/**
	 * Runs every second. An error here must not escape: the scheduler would quietly
	 * stop calling it, and with it reconnecting, the keepalive and idle sleep.
	 */
	void tick()
	{
		try
		{
			tickOnce();
		}
		catch (RuntimeException e)
		{
			log.log(Level.WARNING, "Display update failed", e);
		}
	}

	private void tickOnce()
	{
		long now = clock.getAsLong();
		if (devices.size() < 2 && now - lastScanAt >= RESCAN_MS)
		{
			rescan();
		}
		if (sleeping || current == null)
		{
			return;
		}
		if (now - lastFrameAt >= IDLE_SLEEP_MS)
		{
			log.info("No frames for " + IDLE_SLEEP_MS / 1000 + " s, sleeping the modules");
			sleepAll();
			return;
		}
		draw(false);
	}

	/**
	 * Write the current frame to each module. A module is skipped when it already
	 * shows that image, unless {@code force} is set or it has gone
	 * {@link #KEEPALIVE_MS} without a write: the firmware falls asleep after 60 s
	 * without a command, so an unchanging image still has to be resent.
	 */
	private void draw(boolean force)
	{
		if (current == null)
		{
			return;
		}
		long now = clock.getAsLong();
		// Write the modules in turn, one command each, then pause once: each module
		// still gets its 5 ms between commands, and both update in the time of one.
		Map<Side, MatrixDevice.Update> updates = new EnumMap<>(Side.class);
		for (Side side : Side.values())
		{
			MatrixDevice d = devices.get(side);
			if (d == null)
			{
				continue;
			}
			boolean due = force || now - lastWriteAt.getOrDefault(side, 0L) >= KEEPALIVE_MS;
			MatrixDevice.Update u = d.prepare(current.imageFor(side), shading, due);
			if (u != null)
			{
				updates.put(side, u);
			}
		}
		for (int i = 0; !updates.isEmpty() && i <= Frame.WIDTH; i++)
		{
			for (Iterator<Map.Entry<Side, MatrixDevice.Update>> it = updates.entrySet().iterator(); it.hasNext(); )
			{
				Map.Entry<Side, MatrixDevice.Update> e = it.next();
				try
				{
					devices.get(e.getKey()).send(e.getValue().commands[i]);
				}
				catch (IOException ex)
				{
					it.remove();
					drop(e.getKey(), ex);
				}
			}
			pause();
		}
		for (Map.Entry<Side, MatrixDevice.Update> e : updates.entrySet())
		{
			e.getValue().done();
			lastWriteAt.put(e.getKey(), now);
		}
	}

	private static void pause()
	{
		try
		{
			Thread.sleep(MatrixDevice.WRITE_GAP_MS);
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
	}


	private void sleepAll()
	{
		for (Side side : Side.values())
		{
			MatrixDevice d = devices.get(side);
			if (d == null)
			{
				continue;
			}
			try
			{
				d.sleep(true);
			}
			catch (IOException e)
			{
				drop(side, e);
			}
		}
		sleeping = true;
	}

	private void drop(Side side, IOException e)
	{
		log.log(Level.WARNING, "Lost the " + side.label() + " module: " + e.getMessage());
		MatrixDevice d = devices.remove(side);
		if (d != null)
		{
			d.close();
		}
		publishPorts();
	}

	private void publishPorts()
	{
		Map<Side, String> p = new EnumMap<>(Side.class);
		devices.forEach((side, d) -> p.put(side, d.portName()));
		ports = p;
	}

	void rescan()
	{
		lastScanAt = clock.getAsLong();
		List<MatrixDevice> found;
		try
		{
			Set<String> open = new HashSet<>();
			devices.values().forEach(d -> open.add(d.portName()));
			found = discover.apply(open);
		}
		catch (RuntimeException e)
		{
			log.log(Level.WARNING, "Module scan failed", e);
			return;
		}
		List<MatrixDevice> fresh = new ArrayList<>();
		for (MatrixDevice d : found)
		{
			boolean known = devices.values().stream().anyMatch(k -> k.portName().equals(d.portName()));
			if (known)
			{
				d.close();
			}
			else
			{
				fresh.add(d);
			}
		}
		if (fresh.isEmpty())
		{
			return;
		}
		List<MatrixDevice> all = new ArrayList<>(devices.values());
		all.addAll(fresh);
		Map<Side, MatrixDevice> assigned = sideMap.assign(all);
		for (MatrixDevice d : all)
		{
			if (!assigned.containsValue(d))
			{
				d.close();
			}
		}
		devices.clear();
		devices.putAll(assigned);
		publishPorts();
		for (MatrixDevice d : fresh)
		{
			if (!assigned.containsValue(d))
			{
				continue;
			}
			try
			{
				d.setHardwareBrightness(255);
				log.info("Found module " + d.portName() + " (serial " + d.serialNumber() + ", firmware "
					+ d.version() + ")");
			}
			catch (IOException e)
			{
				log.log(Level.WARNING, "Could not set up " + d.portName(), e);
			}
		}
		for (Map.Entry<Side, MatrixDevice> e : devices.entrySet())
		{
			log.info(e.getKey().label() + " = " + e.getValue().portName());
		}
		if (!sleeping)
		{
			draw(true);
		}
	}

	@Override
	public void close()
	{
		try
		{
			io.submit(() ->
			{
				sleepAll();
				devices.values().forEach(MatrixDevice::close);
				devices.clear();
				publishPorts();
			}).get(3, TimeUnit.SECONDS);
		}
		catch (Exception e)
		{
			log.log(Level.FINE, "close", e);
		}
		io.shutdownNow();
	}
}
