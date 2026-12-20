package com.appleseedtrees.framematrix;

import static com.appleseedtrees.framematrix.ClockArt.H;
import static com.appleseedtrees.framematrix.ClockArt.W;
import static com.appleseedtrees.framematrix.ClockArt.row;
import static com.appleseedtrees.framematrix.ClockArt.set;

import java.time.LocalDate;

/** The date styles, each on one module. */
final class DateFaces
{
	static final String[] WEEKDAYS = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};
	/** Two letters per month, chosen so no two months look alike. */
	static final String[] MONTHS = {"JA", "FE", "MR", "AP", "MY", "JN", "JL", "AU", "SE", "OC", "NO", "DE"};

	private DateFaces()
	{
	}

	/**
	 * @param blink true for the half of each second when today's mark is lit
	 */
	static byte[] render(DateStyle style, LocalDate date, boolean blink)
	{
		byte[] img = new byte[Frame.PIXELS];
		switch (style)
		{
			case WEEKDAY:
				weekday(img, date);
				break;
			case CALENDAR:
				calendar(img, date, blink);
				break;
			case MONTH_BAR:
				monthBar(img, date);
				break;
			case YEAR:
				year(img, date, blink);
				break;
			case DAY_OVER_MONTH:
			default:
				dayOverMonth(img, date);
				break;
		}
		return img;
	}

	/** Weekday 0 for Monday .. 6 for Sunday. */
	private static int weekdayIndex(LocalDate date)
	{
		return date.getDayOfWeek().getValue() - 1;
	}

	/** The day in big digits over the month, with a dot for each weekday and today's lit. */
	static void dayOverMonth(byte[] img, LocalDate date)
	{
		ClockArt.bigPair(img, date.getDayOfMonth(), 3, 255);
		row(img, 13, 1, W - 2, 77);
		ClockArt.bigPair(img, date.getMonthValue(), 16, 204);
		for (int k = 0; k < 7; k++)
		{
			set(img, 1 + k, 29, k == weekdayIndex(date) ? 255 : 38);
		}
	}

	/** The weekday, the day, the month and the year, top to bottom. */
	static void weekday(byte[] img, LocalDate date)
	{
		ClockArt.word(img, WEEKDAYS[weekdayIndex(date)], 1, 255);
		ClockArt.smallPair(img, date.getDayOfMonth(), 10, 255);
		ClockArt.word(img, MONTHS[date.getMonthValue() - 1], 19, 204);
		ClockArt.smallPair(img, date.getYear() % 100, 28, 115);
	}

	/** The day on top, then a dot for each day of the month in weeks: past days lit, today blinking. */
	static void calendar(byte[] img, LocalDate date, boolean blink)
	{
		ClockArt.smallPair(img, date.getDayOfMonth(), 0, 255);
		ClockArt.word(img, MONTHS[date.getMonthValue() - 1], 6, 128);
		// Monday to Friday dim, the weekend brighter.
		for (int k = 0; k < 7; k++)
		{
			set(img, 1 + k, 12, k < 5 ? 90 : 153);
		}
		int first = weekdayIndex(date.withDayOfMonth(1));
		int days = date.lengthOfMonth();
		for (int day = 1; day <= days; day++)
		{
			int pos = first + day - 1;
			int level = day < date.getDayOfMonth() ? 140 : day > date.getDayOfMonth() ? 38 : blink ? 255 : 77;
			set(img, 1 + pos % 7, 14 + (pos / 7) * 2, level);
		}
	}

	/** The day on top and a bar that fills through the month, with a tick at each Monday. */
	static void monthBar(byte[] img, LocalDate date)
	{
		ClockArt.smallPair(img, date.getDayOfMonth(), 0, 255);
		int top = 7;
		int bottom = H - 1;
		for (int y = top; y <= bottom; y++)
		{
			set(img, 0, y, 51);
			set(img, W - 1, y, 51);
		}
		int days = date.lengthOfMonth();
		int level = bottom - (int) Math.round((bottom - top) * date.getDayOfMonth() / (double) days);
		for (int y = level; y <= bottom; y++)
		{
			row(img, y, 2, W - 3, 217);
		}
		for (int day = 1; day <= days; day++)
		{
			if (date.withDayOfMonth(day).getDayOfWeek().getValue() == 1)
			{
				int y = bottom - (int) Math.round((bottom - top) * (day - 1) / (double) days);
				set(img, 1, y, 128);
				set(img, W - 2, y, 128);
			}
		}
	}

	/** The month on top and a line for each month of the year, filled up to today. */
	static void year(byte[] img, LocalDate date, boolean blink)
	{
		ClockArt.word(img, MONTHS[date.getMonthValue() - 1], 1, 255);
		for (int month = 1; month <= 12; month++)
		{
			int y = 10 + (month - 1) * 2;
			int lit;
			if (month < date.getMonthValue())
			{
				lit = W;
			}
			else if (month == date.getMonthValue())
			{
				lit = Math.max(1, (int) Math.round(W * date.getDayOfMonth() / (double) date.lengthOfMonth()));
			}
			else
			{
				lit = 0;
			}
			for (int x = 0; x < W; x++)
			{
				set(img, x, y, x < lit ? 191 : 20);
			}
			if (month == date.getMonthValue() && blink)
			{
				set(img, lit - 1, y, 255);
			}
		}
	}
}
