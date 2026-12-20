package com.appleseedtrees.framematrix;

/** How the date looks on one module. */
public enum DateStyle
{
	DAY_OVER_MONTH("Day over month"),
	WEEKDAY("Weekday words"),
	CALENDAR("Calendar page"),
	MONTH_BAR("Month bar"),
	YEAR("Year of months");

	private final String label;

	DateStyle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static DateStyle parse(String value, DateStyle fallback)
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
