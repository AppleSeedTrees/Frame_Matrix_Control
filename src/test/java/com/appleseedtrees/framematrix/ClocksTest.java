package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;

import org.junit.Test;

/** The clock styles, the date styles, sunrise and sunset, and their settings. */
public class ClocksTest
{
	private static final LocalDate DAY = LocalDate.of(2026, 12, 20);
	private static final SunTimes LONDON = SunTimes.on(DAY, 51.51, -0.13, ZoneOffset.ofHours(0));

	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	private static int lit(byte[] img)
	{
		int n = 0;
		for (byte b : img)
		{
			n += (b & 0xFF) > 0 ? 1 : 0;
		}
		return n;
	}

	private static byte[] clock(ClockStyle style, String time)
	{
		return Clocks.render(style, LocalDateTime.of(DAY, LocalTime.parse(time)), Side.LEFT, LONDON);
	}

	@Test
	public void everyClockDrawsAtAnyTimeOnEitherSide()
	{
		for (ClockStyle style : ClockStyle.values())
		{
			for (int minute = 0; minute < 24 * 60; minute += 37)
			{
				for (Side side : Side.values())
				{
					LocalDateTime t = LocalDateTime.of(DAY, LocalTime.of(minute / 60, minute % 60, minute % 60, 123_000_000));
					assertTrue(style + " at " + t, lit(Clocks.render(style, t, side, LONDON)) > 5);
				}
			}
		}
	}

	@Test
	public void sunClocksWorkWhereTheSunNeverRisesOrSets()
	{
		SunTimes night = SunTimes.on(DAY, 80, 15, ZoneOffset.ofHours(1));
		SunTimes day = SunTimes.on(LocalDate.of(2026, 6, 21), 80, 15, ZoneOffset.ofHours(2));
		assertFalse(night.normal());
		assertFalse(night.isDay(12));
		assertTrue(day.isDay(0));
		for (ClockStyle style : new ClockStyle[] {ClockStyle.SUN_AND_MOON, ClockStyle.SUNRISE})
		{
			for (SunTimes sun : new SunTimes[] {night, day})
			{
				assertTrue(lit(Clocks.render(style, LocalDateTime.of(DAY, LocalTime.NOON), Side.RIGHT, sun)) > 5);
			}
		}
	}

	@Test
	public void londonSunriseAndSunsetInDecemberAndJune()
	{
		// Published times for London: 8:03 and 15:53 on 20 December, 4:43 and 21:21 on 21 June.
		assertEquals(8 + 3 / 60.0, LONDON.rise(), 0.1);
		assertEquals(15 + 53 / 60.0, LONDON.set(), 0.1);
		SunTimes june = SunTimes.on(LocalDate.of(2026, 6, 21), 51.51, -0.13, ZoneOffset.ofHours(1));
		assertEquals(4 + 43 / 60.0, june.rise(), 0.1);
		assertEquals(21 + 21 / 60.0, june.set(), 0.1);
		assertTrue(LONDON.isDay(12));
		assertFalse(LONDON.isDay(20));
		assertEquals(0.5, LONDON.progress((LONDON.rise() + LONDON.set()) / 2), 0.01);
	}

	@Test
	public void sunClocksShowDayAndNightDifferently()
	{
		assertNotEquals(lit(clock(ClockStyle.SUNRISE, "12:30")), lit(clock(ClockStyle.SUNRISE, "23:00")));
		// Noon: the sun is high, so the rows near the top under the hour are lit.
		byte[] noon = clock(ClockStyle.SUNRISE, "12:30");
		int high = 0;
		for (int y = 6; y < 14; y++)
		{
			high += at(noon, 4, y) > 200 ? 1 : 0;
		}
		assertTrue(high > 0);
	}

	@Test
	public void bigDigitsShowTheHoursOverTheMinutes()
	{
		byte[] img = clock(ClockStyle.BIG_DIGITS, "10:42:37.2");
		byte[] expected = new byte[Frame.PIXELS];
		ClockArt.bigPair(expected, 10, 3, 255);
		ClockArt.bigPair(expected, 42, 19, 255);
		for (int y = 0; y < 12; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertEquals(at(expected, x, y), at(img, x, y));
			}
		}
		// The colon is bright in the first half of the second and dim in the second.
		assertEquals(255, at(img, 4, 13));
		assertEquals(64, at(clock(ClockStyle.BIG_DIGITS, "10:42:37.7"), 4, 13));
	}

	@Test
	public void theFlipClockRollsOnlyTheDigitsThatChange()
	{
		byte[] settled = clock(ClockStyle.FLIP, "10:43:05");
		byte[] rolling = clock(ClockStyle.FLIP, "10:43:00.3");
		// The hours didn't change, so they're the same; the last minute digit is mid-roll.
		for (int y = 3; y < 10; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertEquals(at(settled, x, y), at(rolling, x, y));
			}
		}
		boolean differs = false;
		for (int y = 19; y < 26; y++)
		{
			for (int x = 5; x < 9; x++)
			{
				differs |= at(settled, x, y) != at(rolling, x, y);
			}
		}
		assertTrue(differs);
		assertArrayEquals(settled, clock(ClockStyle.FLIP, "10:43:05"));
	}

	@Test
	public void binaryLightsTheBitsOfEachDigit()
	{
		byte[] img = clock(ClockStyle.BINARY, "10:42:37");
		// Second column is the hour's 0: all dim. Fourth column is the minute's 2: only the 2 bit lit.
		for (int bit = 0; bit < 4; bit++)
		{
			assertEquals(46, at(img, 1, 29 - bit * 7));
			assertEquals(bit == 1 ? 255 : 46, at(img, 4, 29 - bit * 7));
		}
		// Last column is the second's 7: bits 1, 2 and 4.
		assertEquals(255, at(img, 7, 29));
		assertEquals(255, at(img, 7, 22));
		assertEquals(255, at(img, 7, 15));
		assertEquals(46, at(img, 7, 8));
	}

	@Test
	public void theDotGridLightsADotForEachMinute()
	{
		byte[] img = clock(ClockStyle.DOT_GRID, "10:42:37");
		int minutes = 0;
		for (int y = 13; y <= 31; y += 2)
		{
			for (int x = 1; x < Frame.WIDTH - 1; x++)
			{
				minutes += at(img, x, y) == 217 ? 1 : 0;
			}
		}
		assertEquals(42, minutes);
	}

	@Test
	public void theEdgeRunsRoundTheModule()
	{
		int perimeter = 2 * (Frame.WIDTH - 1) + 2 * (Frame.HEIGHT - 1);
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (int i = 0; i < perimeter; i++)
		{
			int[] xy = Clocks.edge(i);
			assertTrue(xy[0] == 0 || xy[0] == Frame.WIDTH - 1 || xy[1] == 0 || xy[1] == Frame.HEIGHT - 1);
			seen.add(xy[0] + "," + xy[1]);
		}
		assertEquals(perimeter, seen.size());
	}

	@Test
	public void everyDateStyleDrawsEveryDayOfTheYear()
	{
		for (DateStyle style : DateStyle.values())
		{
			for (LocalDate d = LocalDate.of(2027, 1, 1); d.getYear() == 2027; d = d.plusDays(1))
			{
				assertTrue(style + " " + d, lit(DateFaces.render(style, d, true)) > 5);
			}
		}
	}

	@Test
	public void weekdayAndMonthNamesCanAllBeDrawn()
	{
		for (String w : DateFaces.WEEKDAYS)
		{
			assertTrue(w, ClockArt.canDraw(w));
		}
		for (String m : DateFaces.MONTHS)
		{
			assertTrue(m, ClockArt.canDraw(m));
		}
		assertEquals(12, new java.util.HashSet<>(java.util.Arrays.asList(DateFaces.MONTHS)).size());
	}

	@Test
	public void theCalendarBlinksToday()
	{
		assertNotEquals(lit(DateFaces.render(DateStyle.CALENDAR, DAY, true)) + ":" + java.util.Arrays.hashCode(DateFaces.render(DateStyle.CALENDAR, DAY, true)),
			lit(DateFaces.render(DateStyle.CALENDAR, DAY, false)) + ":" + java.util.Arrays.hashCode(DateFaces.render(DateStyle.CALENDAR, DAY, false)));
	}

	@Test
	public void theMonthBarIsFullOnTheLastDay()
	{
		byte[] last = DateFaces.render(DateStyle.MONTH_BAR, LocalDate.of(2027, 1, 31), true);
		byte[] first = DateFaces.render(DateStyle.MONTH_BAR, LocalDate.of(2027, 1, 1), true);
		assertEquals(217, at(last, 4, 8));
		assertEquals(0, at(first, 4, 8));
	}

	@Test
	public void clockDateAndPlaceSurviveARestart() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		assertEquals(ClockStyle.SMALL_DIGITS, s.clockStyle(Side.LEFT));
		assertEquals(DateStyle.DAY_OVER_MONTH, s.dateStyle(Side.RIGHT));
		assertTrue(Double.isNaN(s.latitude()));
		s.setSource(Side.LEFT, Source.CLOCK);
		s.setClockStyle(Side.LEFT, ClockStyle.SUNRISE);
		s.setSource(Side.RIGHT, Source.DATE);
		s.setDateStyle(Side.RIGHT, DateStyle.CALENDAR);
		s.setLocation(51.5, -0.1);
		Settings back = new Settings(file);
		assertEquals(Source.CLOCK, back.source(Side.LEFT));
		assertEquals(ClockStyle.SUNRISE, back.clockStyle(Side.LEFT));
		assertEquals(Source.DATE, back.source(Side.RIGHT));
		assertEquals(DateStyle.CALENDAR, back.dateStyle(Side.RIGHT));
		assertEquals(51.5, back.latitude(), 1e-9);
		assertEquals(-0.1, back.longitude(), 1e-9);
		back.setLocation(Double.NaN, 3);
		assertTrue(Double.isNaN(new Settings(file).latitude()));
	}

	@Test
	public void coordinatesAreCheckedWhenTyped()
	{
		assertEquals(51.5, Settings.coordinate(" 51,5 ", 90), 1e-9);
		assertTrue(Double.isNaN(Settings.coordinate("north", 90)));
		assertTrue(Double.isNaN(Settings.coordinate("91", 90)));
		assertTrue(Double.isNaN(Settings.coordinate("", 180)));
	}

	@Test
	public void withoutAPlaceTheTimeZoneGivesTheLongitude()
	{
		double[] guess = Compositor.place(Double.NaN, Double.NaN, ZoneOffset.ofHours(1));
		assertEquals(45, guess[0], 1e-9);
		assertEquals(15, guess[1], 1e-9);
		double[] set = Compositor.place(48.86, 2.35, ZoneOffset.ofHours(1));
		assertEquals(2.35, set[1], 1e-9);
	}
}
