package com.appleseedtrees.framematrix;

import java.time.Clock;

/**
 * The countdown timer's state. While it runs it takes over both modules; when
 * it reaches zero it plays a calm ending, then a dim "00" breathes until it is
 * dismissed (or for {@link #DONE_MS}), then it fades back to the normal display.
 *
 * <p>All times come from the clock given, so tests can move time by hand.
 * Thread-safe: the window, the local API and the compositor all use it.
 */
public final class CountdownTimer
{
	/** Longest timer: the minutes display shows two digits. */
	public static final long MAX_SECONDS = 99 * 60 + 59;
	static final long ENDING_MS = 18_000;
	static final long DONE_MS = 120_000;
	static final long FADE_MS = 1_000;

	public enum State
	{
		IDLE,
		RUNNING,
		PAUSED,
		/** Reached zero; the ending animation plays. */
		ENDING,
		/** The ending is over; a dim "00" breathes until dismissed. */
		DONE,
		/** Cancelled or dismissed; fading back to the normal display. */
		FADING
	}

	private final Clock clock;
	private long durationMs;
	/** While running: when it reaches zero. */
	private long endsAt;
	/** While paused: what was left. */
	private long pausedRemaining;
	private boolean running;
	private boolean paused;
	/** When it reached zero, or -1. */
	private long finishedAt = -1;
	/** When the fade back started, or -1. */
	private long fadeFrom = -1;
	/** What the fade fades out of, so the last picture stays the same while it dims. */
	private State fadeOf = State.IDLE;
	private long fadeRemaining;

	public CountdownTimer(Clock clock)
	{
		this.clock = clock;
	}

	/** Start (or restart) a countdown of {@code seconds}, 1..{@link #MAX_SECONDS}. */
	public synchronized void start(long seconds)
	{
		if (seconds < 1 || seconds > MAX_SECONDS)
		{
			throw new IllegalArgumentException("timer must be 1 s to 99 min 59 s, got " + seconds + " s");
		}
		long now = clock.millis();
		durationMs = seconds * 1000;
		endsAt = now + durationMs;
		running = true;
		paused = false;
		finishedAt = -1;
		fadeFrom = -1;
	}

	/** Pause a running timer, or resume a paused one. Does nothing otherwise. */
	public synchronized void togglePause()
	{
		State s = state();
		long now = clock.millis();
		if (s == State.RUNNING)
		{
			pausedRemaining = Math.max(0, endsAt - now);
			paused = true;
		}
		else if (s == State.PAUSED)
		{
			endsAt = now + pausedRemaining;
			paused = false;
		}
	}

	/** Stop the timer, or dismiss the ending, and fade back to the normal display. */
	public synchronized void cancel()
	{
		State s = state();
		if (s == State.IDLE || s == State.FADING)
		{
			return;
		}
		fadeOf = s;
		fadeRemaining = remainingMs();
		fadeFrom = clock.millis();
		running = false;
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
			finishedAt = -1;
			return State.IDLE;
		}
		if (!running)
		{
			return State.IDLE;
		}
		if (paused)
		{
			return State.PAUSED;
		}
		if (now < endsAt)
		{
			return State.RUNNING;
		}
		if (finishedAt < 0)
		{
			finishedAt = endsAt;
		}
		long since = now - finishedAt;
		if (since < ENDING_MS)
		{
			return State.ENDING;
		}
		if (since < ENDING_MS + DONE_MS)
		{
			return State.DONE;
		}
		// Nobody dismissed it: fade back by itself.
		fadeOf = State.DONE;
		fadeRemaining = 0;
		fadeFrom = finishedAt + ENDING_MS + DONE_MS;
		running = false;
		return now - fadeFrom < FADE_MS ? State.FADING : state();
	}

	/** Time left, in ms. 0 once it has reached zero. */
	public synchronized long remainingMs()
	{
		if (fadeFrom >= 0)
		{
			return fadeRemaining;
		}
		if (!running)
		{
			return 0;
		}
		if (paused)
		{
			return pausedRemaining;
		}
		return Math.max(0, endsAt - clock.millis());
	}

	/** The length of the countdown, in ms. */
	public synchronized long durationMs()
	{
		return durationMs;
	}

	/** Fraction of the time left, 1 at the start and 0 at the end. */
	public synchronized double fractionLeft()
	{
		return durationMs <= 0 ? 0 : remainingMs() / (double) durationMs;
	}

	/** Milliseconds since it reached zero (for the ending and the breathing "00"), or -1. */
	public synchronized long msSinceFinished()
	{
		return finishedAt < 0 ? -1 : clock.millis() - finishedAt;
	}

	/** While fading: how far the fade has gone, 0..1. */
	public synchronized double fadeProgress()
	{
		return fadeFrom < 0 ? 1 : Math.min(1, (clock.millis() - fadeFrom) / (double) FADE_MS);
	}

	/** While fading: the state it is fading out of. */
	public synchronized State fadingFrom()
	{
		return fadeOf;
	}

	/** Words for the window and the local API, such as "12:05 left". */
	public synchronized String describe()
	{
		switch (state())
		{
			case RUNNING:
				return clockText(remainingMs()) + " left";
			case PAUSED:
				return "Paused, " + clockText(remainingMs()) + " left";
			case ENDING:
			case DONE:
				return "Time's up";
			default:
				return "Not running";
		}
	}

	/** "mm:ss", rounding up so the display never shows 00:00 while time is left. */
	static String clockText(long ms)
	{
		long s = (ms + 999) / 1000;
		return String.format("%02d:%02d", s / 60, s % 60);
	}
}
