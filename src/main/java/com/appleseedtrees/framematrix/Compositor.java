package com.appleseedtrees.framematrix;

import java.time.Clock;
import java.time.LocalTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Decides what each side shows. Every {@link #TICK_MS} it builds the image for
 * each side from that side's chosen {@link Source} and hands both to the
 * {@link DisplayManager}. When nothing is lit, the modules go to sleep.
 */
public final class Compositor implements FrameSink, AutoCloseable
{
	private static final Logger log = Logger.getLogger(Compositor.class.getName());

	/** 10 frames a second: smooth enough for the flames, within what the USB link keeps up with. */
	static final long TICK_MS = 100;
	/** An app that has sent nothing for this long counts as gone. The RuneLite plugin resends every 10 s. */
	static final long APP_TIMEOUT_MS = 30_000;
	static final long IDENTIFY_MS = 4_000;

	/** What the modules are showing now, for the window's preview. */
	public static final class Snapshot
	{
		public final byte[] left;
		public final byte[] right;
		public final int peak;
		public final boolean appSending;

		Snapshot(byte[] left, byte[] right, int peak, boolean appSending)
		{
			this.left = left;
			this.right = right;
			this.peak = peak;
			this.appSending = appSending;
		}

		public byte[] image(Side side)
		{
			return side == Side.LEFT ? left : right;
		}
	}

	private final DisplayManager displays;
	private final Settings settings;
	private final SystemStats stats;
	private final Clock clock;
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "compositor");
		t.setDaemon(true);
		return t;
	});

	private volatile Frame appFrame;
	private volatile long appFrameAt;
	private volatile long identifyUntil;
	private volatile Snapshot snapshot = new Snapshot(new byte[Frame.PIXELS], new byte[Frame.PIXELS],
		Shading.DEFAULT_PEAK, false);
	private boolean dark = true;
	/** Eased readings, so bars glide instead of jumping every half second. */
	private double cpu;
	private double memory;

	public Compositor(DisplayManager displays, Settings settings, SystemStats stats, Clock clock)
	{
		this.displays = displays;
		this.settings = settings;
		this.stats = stats;
		this.clock = clock;
	}

	public void start()
	{
		timer.scheduleWithFixedDelay(() ->
		{
			try
			{
				tick();
			}
			catch (RuntimeException e)
			{
				log.log(Level.WARNING, "Compositor tick failed", e);
			}
		}, 0, TICK_MS, TimeUnit.MILLISECONDS);
	}

	@Override
	public void submit(Frame frame)
	{
		appFrame = frame;
		appFrameAt = clock.millis();
	}

	@Override
	public void clear()
	{
		appFrame = null;
	}

	/** Show L and R on the modules for a few seconds, so the user can check the sides. */
	public void identify()
	{
		identifyUntil = clock.millis() + IDENTIFY_MS;
	}

	public Snapshot snapshot()
	{
		return snapshot;
	}

	public boolean appSending()
	{
		Frame f = appFrame;
		return f != null && clock.millis() - appFrameAt < APP_TIMEOUT_MS;
	}

	/** Build both images and send them. Package-private for tests. */
	synchronized void tick()
	{
		long now = clock.millis();
		boolean app = appSending();
		cpu += (stats.cpu() - cpu) * 0.25;
		memory += (stats.memory() - memory) * 0.3;
		byte[] left;
		byte[] right;
		if (now < identifyUntil)
		{
			left = Glyphs.bigLetter('L');
			right = Glyphs.bigLetter('R');
		}
		else
		{
			left = imageFor(Side.LEFT, app);
			right = imageFor(Side.RIGHT, app);
		}
		int peak = Settings.peakFor(settings.brightness());
		snapshot = new Snapshot(left == null ? new byte[Frame.PIXELS] : left,
			right == null ? new byte[Frame.PIXELS] : right, peak, app);

		if (left == null && right == null)
		{
			if (!dark)
			{
				displays.clear();
				dark = true;
			}
			return;
		}
		dark = false;
		displays.submit(new Frame(snapshot.left, snapshot.right, peak, false));
	}

	private byte[] imageFor(Side side, boolean app)
	{
		switch (settings.source(side))
		{
			case APPS:
				return app ? appFrame.imageFor(side) : null;
			case CPU:
				return FlameBar.render(cpu, clock.millis() / 1000.0);
			case MEMORY:
				return DashMeter.render(memory, clock.millis() / 1000.0);
			case CLOCK:
				return ClockFace.render(LocalTime.now(clock));
			case OFF:
			default:
				return null;
		}
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
