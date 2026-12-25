package com.appleseedtrees.framematrix;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * The clock alarm's state. At the set time it rings: the chosen timer ending
 * plays over both modules, again and again, with its sound, until it is
 * stopped or snoozed, or for {@link #RING_MS} at most. Then it fades back to
 * the normal display.
 *
 * <p>All times come from the clock given, so tests can move time by hand.
 */
public final class AlarmClock
{
	/** The longest it rings with nobody there. */
	static final long RING_MS = 10 * 60_000L;
	static final long SNOOZE_MS = 9 * 60_000L;
	static final long FADE_MS = CountdownTimer.FADE_MS;

	public enum State
	{
		IDLE,
		RINGING,
		SNOOZED,
		FADING
	}

	private final Clock clock;
	private long ringingFrom = -1;
	private long snoozedUntil = -1;
	private long fadeFrom = -1;
	/** How long it had rung when it stopped, so the fade starts from the same picture. */
	private long lastRingMs;
	/** The date and minute it last rang for, so it rings once per set time. */
	private LocalDateTime rangFor;

	public AlarmClock(Clock clock)
	{
		this.clock = clock;
	}

	/**
	 * Ring if the set time has come. Call often (each frame is fine).
	 *
	 * @return true when it just started ringing for the set time (not after a snooze)
	 */
	public synchronized boolean check(boolean on, LocalTime at, AlarmRepeat repeat)
	{
		long now = clock.millis();
		if (snoozedUntil >= 0 && now >= snoozedUntil)
		{
			snoozedUntil = -1;
			ringingFrom = now;
		}
		if (!on || at == null)
		{
			return false;
		}
		LocalDateTime local = LocalDateTime.now(clock);
		LocalDateTime target = local.toLocalDate().atTime(at.getHour(), at.getMinute());
		// Ring within the set minute only, so turning it on at 7:45 for 7:30 doesn't ring now.
		boolean due = !local.isBefore(target) && local.isBefore(target.plusMinutes(1));
		if (!due || target.equals(rangFor) || !repeat.ringsOn(local.toLocalDate()))
		{
			return false;
		}
		rangFor = target;
		ringingFrom = now;
		snoozedUntil = -1;
		fadeFrom = -1;
		return true;
	}

	public synchronized State state()
	{
		long now = clock.millis();
		if (fadeFrom >= 0)
		{
			if (now - fadeFrom < FADE_MS)
			{
				return State.FADING;
			}
			fadeFrom = -1;
		}
		if (snoozedUntil >= 0)
		{
			return State.SNOOZED;
		}
		if (ringingFrom < 0)
		{
			return State.IDLE;
		}
		if (now - ringingFrom >= RING_MS)
		{
			// Nobody stopped it: stop by itself.
			lastRingMs = now - ringingFrom;
			ringingFrom = -1;
			fadeFrom = now;
			return State.FADING;
		}
		return State.RINGING;
	}

	/** Ring now, as at the set time; for the window's Test button. */
	public synchronized void ringNow()
	{
		ringingFrom = clock.millis();
		snoozedUntil = -1;
		fadeFrom = -1;
	}

	/** Milliseconds since it started ringing (or started again after a snooze); while fading, how long it had rung. */
	public synchronized long msRinging()
	{
		return ringingFrom < 0 ? lastRingMs : clock.millis() - ringingFrom;
	}

	/** Stop ringing for {@link #SNOOZE_MS}, then ring again. */
	public synchronized void snooze()
	{
		if (state() != State.RINGING)
		{
			return;
		}
		lastRingMs = clock.millis() - ringingFrom;
		ringingFrom = -1;
		snoozedUntil = clock.millis() + SNOOZE_MS;
		fadeFrom = clock.millis();
	}

	/** Stop ringing (or cancel a snooze) and fade back. */
	public synchronized void stop()
	{
		State s = state();
		if (s == State.IDLE || s == State.FADING)
		{
			return;
		}
		if (ringingFrom >= 0)
		{
			lastRingMs = clock.millis() - ringingFrom;
		}
		ringingFrom = -1;
		snoozedUntil = -1;
		fadeFrom = s == State.RINGING ? clock.millis() : -1;
	}

	/** While fading: how far, 0..1. */
	public synchronized double fadeProgress()
	{
		return fadeFrom < 0 ? 1 : Math.min(1, (clock.millis() - fadeFrom) / (double) FADE_MS);
	}

	/** Milliseconds until a snoozed alarm rings again, or -1. */
	public synchronized long snoozeLeftMs()
	{
		return snoozedUntil < 0 ? -1 : Math.max(0, snoozedUntil - clock.millis());
	}

	/** When it next rings, for the window, such as "Rings tomorrow at 07:30". */
	public static String next(boolean on, LocalTime at, AlarmRepeat repeat, LocalDateTime now)
	{
		if (!on || at == null)
		{
			return "Alarm off";
		}
		LocalDate day = now.toLocalDate();
		LocalDateTime when = day.atTime(at);
		if (!when.isAfter(now))
		{
			day = day.plusDays(1);
		}
		for (int i = 0; i < 8 && !repeat.ringsOn(day); i++)
		{
			day = day.plusDays(1);
		}
		String which = day.equals(now.toLocalDate()) ? "today"
			: day.equals(now.toLocalDate().plusDays(1)) ? "tomorrow"
			: "on " + day.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
		return String.format("Rings %s at %02d:%02d", which, at.getHour(), at.getMinute());
	}
}
