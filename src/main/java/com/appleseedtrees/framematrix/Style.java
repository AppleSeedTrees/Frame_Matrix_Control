package com.appleseedtrees.framematrix;

/** How a PC reading is drawn. */
public enum Style
{
	FLAMES("Flames"),
	DASHBOARD("Dashboard"),
	RAIN("Rain"),
	WATERFALL("Waterfall");

	private final String label;

	Style(String label)
	{
		this.label = label;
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
