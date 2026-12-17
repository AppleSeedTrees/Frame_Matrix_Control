package com.appleseedtrees.framematrix;

/**
 * The built-in animations. Each is a pure function of time and side, drawn at
 * full range (0..255); Brightness and Contrast apply as for any picture, and
 * the screen lock draws them dimmer. The two modules move together but not in
 * lockstep, so a pair looks alive rather than mirrored.
 */
public enum Animation implements Playable
{
	BREATHING("Breathing"),
	WAVES("Waves"),
	RAIN("Rain"),
	STARFIELD("Starfield"),
	TWINKLE("Twinkle"),
	EMBERS("Embers"),
	CODE_RAIN("Code rain"),
	PLASMA("Plasma"),
	LAVA_LAMP("Lava lamp"),
	AURORA("Aurora"),
	BOUNCING_BALL("Bouncing ball"),
	COMET("Comet"),
	RIPPLES("Ripples"),
	STRIPES("Stripes"),
	TUNNEL("Tunnel"),
	HELIX("Helix"),
	CLOUDS("Clouds"),
	LIFE("Life"),
	PENDULUMS("Pendulums"),
	HEARTBEAT("Heartbeat");

	private final String label;

	Animation(String label)
	{
		this.label = label;
	}

	/** One frame, levels 0..255. */
	@Override
	public byte[] render(double seconds, Side side)
	{
		return Animations.render(this, seconds, side);
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static Animation parse(String value, Animation fallback)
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
