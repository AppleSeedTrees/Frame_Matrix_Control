package com.appleseedtrees.framematrix;

/**
 * The sounds the timer and the alarm can make. Every one is made in code by
 * {@link SoundSynth}, so there are no sound files and nothing to license.
 */
public enum AlarmSound
{
	NONE("No sound"),
	MATCH("Matches the animation"),
	CHIME("Chime"),
	BELL("Bell"),
	BEEPS("Beeps"),
	SOFT_PULSE("Soft pulse"),
	DROPS("Water drops"),
	WAVES("Waves"),
	SWELL("Swell"),
	WIND("Wind"),
	UFO("UFO"),
	ARPEGGIO("Arpeggio"),
	BUBBLES("Bubbles");

	private final String label;

	AlarmSound(String label)
	{
		this.label = label;
	}

	/** The sound that goes with a timer ending, for {@link #MATCH}. */
	static AlarmSound matching(TimerEnding ending)
	{
		switch (ending)
		{
			case RIPPLES:
				return DROPS;
			case TIDE:
				return WAVES;
			case SWELL:
				return SWELL;
			case CLOUDS:
				return WIND;
			case STARFIELD:
				return UFO;
			case HELIX:
				return ARPEGGIO;
			case FIZZ:
				return BUBBLES;
			default:
				return CHIME;
		}
	}

	/** What actually plays: {@link #MATCH} becomes the ending's own sound; {@link #NONE} is null. */
	AlarmSound resolve(TimerEnding ending)
	{
		if (this == NONE)
		{
			return null;
		}
		return this == MATCH ? matching(ending) : this;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static AlarmSound parse(String value, AlarmSound fallback)
	{
		if (value == null)
		{
			return fallback;
		}
		try
		{
			return valueOf(value.trim().toUpperCase());
		}
		catch (IllegalArgumentException e)
		{
			return fallback;
		}
	}
}
