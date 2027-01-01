package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** Reading Open-Meteo's forecast, when it is asked for, and the five weather displays. */
public class WeatherTest
{
	/** An answer in the layout Open-Meteo's documentation gives, for 6 December 2026. */
	static final String SAMPLE = "{\"latitude\":52.52,\"longitude\":13.42,\"utc_offset_seconds\":0,"
		+ "\"timezone\":\"GMT\","
		+ "\"current\":{\"time\":\"2026-12-06T12:30\",\"interval\":900,\"temperature_2m\":-2.4,"
		+ "\"weather_code\":61,\"is_day\":1,\"precipitation\":0.4},"
		+ "\"hourly\":{\"time\":[\"2026-12-06T12:00\",\"2026-12-06T13:00\",\"2026-12-06T14:00\"],"
		+ "\"temperature_2m\":[-2.4,-1.0,null],\"precipitation_probability\":[80,65,20]},"
		+ "\"minutely_15\":{\"time\":[\"2026-12-06T12:30\",\"2026-12-06T12:45\"],\"precipitation\":[0.0,0.6]},"
		+ "\"daily\":{\"time\":[\"2026-12-06\",\"2026-12-07\"],\"weather_code\":[61,0],"
		+ "\"temperature_2m_max\":[1.5,4.0],\"temperature_2m_min\":[-3.0,-1.0],"
		+ "\"sunrise\":[\"2026-12-06T07:55\",\"2026-12-07T07:56\"],\"sunset\":[\"2026-12-06T15:52\",\"2026-12-07T15:52\"]}}";

	private static int lit(byte[] img)
	{
		int n = 0;
		for (byte b : img)
		{
			n += (b & 0xFF) > 0 ? 1 : 0;
		}
		return n;
	}

	@Test
	public void readsTheForecast()
	{
		Weather w = Weather.parse(SAMPLE, false, 1000);
		assertEquals(-2.4, w.temperature(), 1e-9);
		assertEquals(Weather.Kind.RAIN, w.kind());
		assertTrue(w.day());
		assertEquals(3, w.hourTemperature().length);
		assertTrue(Double.isNaN(w.hourTemperature()[2]));
		assertEquals(65, w.hourRainChance()[1]);
		assertEquals(0.6, w.rain15()[1], 1e-9);
		assertEquals(1.5, w.todayHigh(), 1e-9);
		assertEquals(-3.0, w.todayLow(), 1e-9);
		assertEquals(LocalDateTime.of(2026, 12, 6, 7, 55), w.sunrise());
		assertEquals(LocalDateTime.of(2026, 12, 6, 15, 52), w.sunset());
	}

	@Test
	public void refusesAnErrorOrNonsense()
	{
		for (String bad : new String[] {"{\"error\":true,\"reason\":\"Latitude must be in range\"}", "not json", "{}"})
		{
			try
			{
				Weather.parse(bad, false, 0);
				throw new AssertionError("accepted " + bad);
			}
			catch (IllegalArgumentException expected)
			{
				// as it should
			}
		}
	}

	@Test
	public void weatherCodesBecomeKinds()
	{
		assertEquals(Weather.Kind.CLEAR, Weather.kind(0));
		assertEquals(Weather.Kind.PARTLY_CLOUDY, Weather.kind(2));
		assertEquals(Weather.Kind.CLOUDY, Weather.kind(3));
		assertEquals(Weather.Kind.FOG, Weather.kind(48));
		assertEquals(Weather.Kind.RAIN, Weather.kind(53));
		assertEquals(Weather.Kind.RAIN, Weather.kind(81));
		assertEquals(Weather.Kind.SNOW, Weather.kind(73));
		assertEquals(Weather.Kind.SNOW, Weather.kind(86));
		assertEquals(Weather.Kind.STORM, Weather.kind(95));
	}

	@Test
	public void everyStyleDrawsEveryKindOfWeather()
	{
		for (int code : new int[] {0, 2, 3, 45, 61, 73, 95})
		{
			for (boolean day : new boolean[] {true, false})
			{
				Weather w = new Weather(-12, code, day, 1.2, new double[] {-12, -10, -9, -11},
					new int[] {10, 40, 70, -1}, new double[] {0, 0.3, 2.5, Double.NaN},
					new double[] {-14, -9, -20}, new double[] {-8, -2, 3}, new int[] {code, 0, 73},
					null, null, false, 0);
				for (WeatherStyle style : WeatherStyle.values())
				{
					for (double t = 0; t < 4; t += 0.7)
					{
						assertTrue(style + " code " + code, lit(WeatherFaces.render(style, w, t, Side.LEFT)) > 3);
					}
				}
			}
		}
	}

	@Test
	public void withoutAForecastEachStyleSaysSo()
	{
		byte[] none = WeatherFaces.render(WeatherStyle.TEMPERATURE, null, 0, Side.LEFT);
		assertTrue(lit(none) > 0);
		for (WeatherStyle style : WeatherStyle.values())
		{
			assertEquals(lit(none), lit(WeatherFaces.render(style, null, 0, Side.RIGHT)));
		}
	}

	@Test
	public void temperaturesOfEverySizeFit()
	{
		for (double v : new double[] {-40, -9, -0.4, 0, 7, 23, 99, 104})
		{
			byte[] img = new byte[Frame.PIXELS];
			WeatherFaces.degrees(img, v, 0, 255, true);
			assertTrue("drew " + v, lit(img) > 3);
		}
	}

	@Test
	public void rainSoonCountsTheMinutes()
	{
		Weather w = Weather.parse(SAMPLE, false, 0);
		byte[] img = WeatherFaces.render(WeatherStyle.RAIN_2_HOURS, w, 0, Side.LEFT);
		byte[] fifteen = new byte[Frame.PIXELS];
		ClockArt.smallPair(fifteen, 15, 0, 255);
		for (int y = 0; y < 5; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertEquals(fifteen[Frame.index(x, y)], img[Frame.index(x, y)]);
			}
		}
	}

	/** A service with a fake Open-Meteo, a clock moved by hand and a place set or not. */
	private static final class Harness
	{
		long now = 1_000_000;
		double[] place = {48.86, 2.35};
		boolean wanted = true;
		boolean fail;
		final List<String> asked = new ArrayList<>();
		final WeatherService service = new WeatherService(() -> place, () -> false, () -> now, url ->
		{
			asked.add(url);
			if (fail)
			{
				throw new IOException("offline");
			}
			return SAMPLE;
		});

		Harness()
		{
			service.setWanted(() -> wanted);
		}
	}

	@Test
	public void asksOnlyWhenSomethingShowsTheWeatherAndThePlaceIsSet()
	{
		Harness h = new Harness();
		h.wanted = false;
		h.service.check();
		assertTrue(h.asked.isEmpty());
		h.wanted = true;
		h.place = new double[] {Double.NaN, Double.NaN};
		h.service.check();
		assertTrue(h.asked.isEmpty());
		assertTrue(h.service.status().contains("latitude"));
		h.place = new double[] {48.86, 2.35};
		h.service.check();
		assertEquals(1, h.asked.size());
		assertNotNull(h.service.latest());
		assertTrue(h.service.status().contains("Open-Meteo"));
	}

	@Test
	public void asksEveryFifteenMinutesAndAgainWhenThePlaceChanges()
	{
		Harness h = new Harness();
		h.service.check();
		h.now += 60_000;
		h.service.check();
		assertEquals(1, h.asked.size());
		h.now += WeatherService.REFRESH_MS;
		h.service.check();
		assertEquals(2, h.asked.size());
		h.place = new double[] {51.5, -0.1};
		h.service.check();
		assertEquals(3, h.asked.size());
	}

	@Test
	public void waitsAfterAFailureAndDropsAnOldForecast()
	{
		Harness h = new Harness();
		h.service.check();
		h.fail = true;
		h.now += WeatherService.REFRESH_MS;
		h.service.check();
		assertEquals(2, h.asked.size());
		assertTrue(h.service.status().contains("couldn't reach"));
		assertNotNull(h.service.latest());
		h.now += 60_000;
		h.service.check();
		assertEquals("waits before trying again", 2, h.asked.size());
		h.now += WeatherService.STALE_MS;
		assertNull(h.service.latest());
	}

	@Test
	public void thePlaceIsRoundedToAboutAKilometre()
	{
		String url = WeatherService.url(48.85661, 2.35222, true);
		assertTrue(url, url.contains("latitude=48.86&longitude=2.35"));
		assertTrue(url.contains("temperature_unit=fahrenheit"));
		assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?"));
		assertFalse(WeatherService.url(1, 2, false).contains("fahrenheit"));
	}

	@Test
	public void sunClocksTakeOpenMeteosTimesWhenTheForecastHasToday()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> Reading.unavailable("none"), clock);
		settings.setSource(Side.LEFT, Source.CLOCK);
		settings.setClockStyle(Side.LEFT, ClockStyle.SUNRISE);
		assertTrue(c.usesWeather());
		assertTrue(c.sunText(), c.sunText().contains("worked out here"));
		Weather w = Weather.parse(SAMPLE, false, clock.millis());
		c.setWeather(() -> w, () -> "ok");
		assertEquals("Sunrise 7:55, sunset 15:52 (Open-Meteo)", c.sunText());
		settings.setClockStyle(Side.LEFT, ClockStyle.BIG_DIGITS);
		assertFalse(c.usesWeather());
		settings.setSource(Side.RIGHT, Source.WEATHER);
		assertTrue(c.usesWeather());
	}

	@Test
	public void weatherSettingsSurviveARestart() throws IOException
	{
		java.nio.file.Path file = java.nio.file.Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		assertEquals(WeatherStyle.TEMPERATURE, s.weatherStyle(Side.LEFT));
		assertFalse(s.fahrenheit());
		s.setWeatherStyle(Side.LEFT, WeatherStyle.WEEK);
		s.setFahrenheit(true);
		Settings back = new Settings(file);
		assertEquals(WeatherStyle.WEEK, back.weatherStyle(Side.LEFT));
		assertTrue(back.fahrenheit());
	}
}
