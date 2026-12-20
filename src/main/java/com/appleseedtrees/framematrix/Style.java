package com.appleseedtrees.framematrix;

/** How a PC reading is drawn. */
public enum Style
{
	FLAMES("Flames"),
	DASHBOARD("Dashboard"),
	RAIN("Rain"),
	WATERFALL("Waterfall"),
	/** Animated bars: one of the animations plays inside a bar that rises and falls with the reading. */
	HELIX("Helix bar", Animation.HELIX),
	CLOUDS("Clouds bar", Animation.CLOUDS),
	STRIPES("Stripes bar", Animation.STRIPES),
	PLASMA("Plasma bar", Animation.PLASMA),
	WAVES("Waves bar", Animation.WAVES),
	/** Drawn bars with something alive inside them; see {@link ExtraBars}. */
	FIZZ("Soda fizz bar"),
	LIGHTNING("Lightning bar"),
	EQUALIZER("Equalizer bar"),
	STARFIELD("Starfield bar"),
	VINE("Vine bar"),
	/** Still bars: only the level moves; see {@link StaticBars}. */
	PILLAR("Pillar"),
	SEGMENTS("Segments"),
	THERMOMETER("Thermometer"),
	GLASS_TUBE("Glass tube"),
	GRADIENT("Gradient"),
	BRICKS("Bricks"),
	DOTS("Dots"),
	ZONES("Zones"),
	COLUMN_3D("3D column"),
	TOWER("Tower");

	private final String label;
	private final Animation animation;

	Style(String label)
	{
		this(label, null);
	}

	Style(String label, Animation animation)
	{
		this.label = label;
		this.animation = animation;
	}

	/** The animation that plays inside the bar, or null for the drawn styles. */
	public Animation animation()
	{
		return animation;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static Style parse(String value, Style fallback)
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
