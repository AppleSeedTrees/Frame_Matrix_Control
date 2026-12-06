package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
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
	/** With no frame from the plugin for this long, put the modules to sleep. */
	static final long IDLE_SLEEP_MS = 30_000;
	/** Look for modules again this often while one is missing. */
	static final long RESCAN_MS = 5_000;

	private final Supplier<List<MatrixDevice>> discover;
	private final SideMap sideMap;
	private final ScheduledExecutorService io = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "led-matrix-io");
		t.setDaemon(true);
		return t;
	});

	private final Map<Side, MatrixDevice> devices = new EnumMap<>(Side.class);
	private Frame current;
	private Shading shading = Shading.defaults();
	private long lastFrameAt;
	private long lastWriteAt;
	private boolean sleeping = true;
	private long lastScanAt;

	public DisplayManager(Supplier<List<MatrixDevice>> discover, SideMap sideMap)
	{
		this.discover = discover;
		this.sideMap = sideMap;
	}

	public void start()
	{
		io.execute(this::rescan);
		io.scheduleWithFixedDelay(this::tick, 1, 1, TimeUnit.SECONDS);
	}

	/** Queue a frame from the plugin. */
	public void submit(Frame frame)
	{
		io.execute(() -> apply(frame));
	}

	/** Plugin says it is shutting down or logged out: sleep now. */
	public void clear()
	{
		io.execute(() ->
		{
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

	public boolean isSleeping()
	{
		return sleeping;
	}

	// ---- I/O thread only below -------------------------------------------------

	void apply(Frame frame)
	{
		long now = System.currentTimeMillis();
		lastFrameAt = now;
		current = frame;
		if (frame.peak() > 0 && frame.peak() != shading.peak())
		{
			shading = new Shading(frame.peak(), Shading.DEFAULT_FLOOR, Shading.DEFAULT_GAMMA);
		}
		boolean woke = sleeping;
		sleeping = false;
		draw(woke);
	}

	void tick()
	{
		long now = System.currentTimeMillis();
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
			log.info("No frames from RuneLite for " + IDLE_SLEEP_MS / 1000 + " s, sleeping the modules");
			sleepAll();
			return;
		}
		if (now - lastWriteAt >= KEEPALIVE_MS)
		{
			draw(true);
		}
	}

	private void draw(boolean force)
	{
		if (current == null)
		{
			return;
		}
		for (Side side : Side.values())
		{
			MatrixDevice d = devices.get(side);
			if (d == null)
			{
				continue;
			}
			try
			{
				d.show(current.imageFor(side), shading, force);
			}
			catch (IOException e)
			{
				drop(side, e);
			}
		}
		lastWriteAt = System.currentTimeMillis();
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
	}

	void rescan()
	{
		lastScanAt = System.currentTimeMillis();
		List<MatrixDevice> found;
		try
		{
			found = discover.get();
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
			}).get(3, TimeUnit.SECONDS);
		}
		catch (Exception e)
		{
			log.log(Level.FINE, "close", e);
		}
		io.shutdownNow();
	}
}
