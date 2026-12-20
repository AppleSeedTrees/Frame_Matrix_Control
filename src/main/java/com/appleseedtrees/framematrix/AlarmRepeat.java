package com.appleseedtrees.framematrix;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** On which days the alarm rings. */
public enum AlarmRepeat
{
	EVERY_DAY("Every day"),
	WEEKDAYS("Monday to Friday"),
	WEEKENDS("Saturday and Sunday"),
	ONCE("Once");

	private final String label;

	AlarmRepeat(String label)
	{
		this.label = label;
	}

	/** Whether the alarm rings on this date. Once rings on any day, then turns itself off. */
	boolean ringsOn(LocalDate date)
	{
		boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
		switch (this)
		{
			case WEEKDAYS:
				return !weekend;
			case WEEKENDS:
				return weekend;
			default:
				return true;
		}
	}

	@Override
	public String toString()
	{
		return label;
	}

	public static AlarmRepeat parse(String value, AlarmRepeat fallback)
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
