package com.appleseedtrees.framematrix;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Picks the reading for a side in auto mode: either a rotation through the
 * readings this computer has, or whatever is unusual right now (hot, busy, low
 * battery, a game on the dGPU), falling back to CPU when all is calm.
 */
final class AutoMode
{
	/** The readings a rotation goes through, in order, skipping any this computer lacks. */
	static final Metric[] ROTATION = {
		Metric.CPU, Metric.MEMORY, Metric.TEMPERATURE, Metric.GPU_DISCRETE, Metric.GPU_INTEGRATED,
		Metric.NETWORK, Metric.FAN, Metric.BATTERY,
	};
	/** What "show what's unusual" shows when nothing is. */
	static final Metric CALM = Metric.CPU;
	/** Once something unusual is on screen, it stays at least this long, so the module doesn't flicker. */
	static final long HOLD_MS = 10_000;
	/** On battery at or below this charge counts as unusual. */
	static final int LOW_BATTERY = 20;

	private Metric showing = CALM;
	/** When the current reading went on screen, and when it was last unusual. */
	private long since;
	private long lastUnusual;

	/**
	 * The reading a rotation shows now. Both sides can rotate; the right one
	 * starts half way round, so they rarely show the same thing.
	 */
	static Metric rotate(long nowMs, Side side, int seconds, Function<Metric, Reading> read)
	{
		List<Metric> have = new ArrayList<>();
		for (Metric m : ROTATION)
		{
			Reading r = read.apply(m);
			if (r.available && !r.asleep)
			{
				have.add(m);
			}
		}
		if (have.isEmpty())
		{
			return CALM;
		}
		long step = Math.floorDiv(nowMs, Math.max(1, seconds) * 1000L);
		int offset = side == Side.RIGHT ? have.size() / 2 : 0;
		return have.get((int) Math.floorMod(step + offset, (long) have.size()));
	}

	/**
	 * How unusual a reading is: 1 or more means worth showing, higher means more
	 * pressing; 0 when it is normal or missing.
	 */
	static double severity(Metric metric, Reading r, int dischargingPercent)
	{
		if (metric == Metric.BATTERY)
		{
			return dischargingPercent >= 0 && dischargingPercent <= LOW_BATTERY
				? 1 + (LOW_BATTERY - dischargingPercent) / (double) LOW_BATTERY : 0;
		}
		if (r == null || !r.available || r.asleep)
		{
			return 0;
		}
		switch (metric)
		{
			case TEMPERATURE:
			case GPU_TEMP:
				// The dashboard number is °C here.
				return r.digits >= 85 ? r.digits / 85.0 + 0.2 : 0;
			case CPU:
				return r.fraction >= 0.85 ? r.fraction / 0.85 : 0;
			case MEMORY:
				return r.fraction >= 0.9 ? r.fraction / 0.9 : 0;
			case GPU_DISCRETE:
				return r.fraction >= 0.6 ? r.fraction / 0.6 : 0;
			case FAN:
				return r.fraction >= 0.85 ? r.fraction / 0.85 : 0;
			case DISK_SPACE:
				return r.fraction >= 0.9 ? r.fraction / 0.9 : 0;
			default:
				return 0;
		}
	}

	/** The readings "show what's unusual" watches. */
	static final Metric[] WATCHED = {
		Metric.TEMPERATURE, Metric.GPU_TEMP, Metric.BATTERY, Metric.CPU, Metric.MEMORY, Metric.GPU_DISCRETE,
		Metric.FAN, Metric.DISK_SPACE,
	};

	/**
	 * The reading to show now: the most unusual one, or CPU when all is calm.
	 * A problem stays on screen at least {@link #HOLD_MS}, and for that long
	 * after it passes, so a reading hovering at a limit doesn't flicker.
	 */
	Metric unusual(long nowMs, Function<Metric, Reading> read, IntSupplier battery)
	{
		Metric worst = null;
		double worstSeverity = 0;
		int charge = battery.getAsInt();
		for (Metric m : WATCHED)
		{
			double s = severity(m, read.apply(m), charge);
			if (s >= 1 && s > worstSeverity)
			{
				worst = m;
				worstSeverity = s;
			}
		}
		boolean showingUnusual = showing != CALM && severity(showing, read.apply(showing), charge) >= 1;
		if (showingUnusual)
		{
			lastUnusual = nowMs;
		}
		if (worst != null && worst != showing && (showing == CALM || !showingUnusual || nowMs - since >= HOLD_MS))
		{
			showing = worst;
			since = nowMs;
			lastUnusual = nowMs;
		}
		else if (worst == null && showing != CALM && nowMs - lastUnusual >= HOLD_MS && nowMs - since >= HOLD_MS)
		{
			showing = CALM;
			since = nowMs;
		}
		return showing;
	}
}
