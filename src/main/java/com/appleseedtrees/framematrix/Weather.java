package com.appleseedtrees.framematrix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * One forecast from Open-Meteo: what it's like now, the next 12 hours, the
 * next 2 hours in 15-minute steps, the next 7 days, and today's sunrise and
 * sunset. Temperatures are in the unit that was asked for.
 *
 * @param fetchedAt when it was read, in milliseconds since 1970
 */
record Weather(
	double temperature, int code, boolean day, double precipitation,
	double[] hourTemperature, int[] hourRainChance,
	double[] rain15,
	double[] dayLow, double[] dayHigh, int[] dayCode,
	LocalDateTime sunrise, LocalDateTime sunset,
	boolean fahrenheit, long fetchedAt)
{
	/** The kinds of weather the displays draw, from the WMO codes Open-Meteo uses. */
	enum Kind
	{
		CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, STORM
	}

	static Kind kind(int code)
	{
		if (code <= 1)
		{
			return Kind.CLEAR;
		}
		if (code == 2)
		{
			return Kind.PARTLY_CLOUDY;
		}
		if (code == 3)
		{
			return Kind.CLOUDY;
		}
		if (code == 45 || code == 48)
		{
			return Kind.FOG;
		}
		if ((code >= 71 && code <= 77) || code == 85 || code == 86)
		{
			return Kind.SNOW;
		}
		if (code >= 95)
		{
			return Kind.STORM;
		}
		if (code >= 51 && code <= 82)
		{
			return Kind.RAIN;
		}
		return Kind.CLOUDY;
	}

	Kind kind()
	{
		return kind(code);
	}

	/** Today's high, or the current temperature when the forecast has no days. */
	double todayHigh()
	{
		return dayHigh.length > 0 ? dayHigh[0] : temperature;
	}

	double todayLow()
	{
		return dayLow.length > 0 ? dayLow[0] : temperature;
	}

	/**
	 * Read Open-Meteo's answer to the request {@link WeatherService#url} makes.
	 *
	 * @throws IllegalArgumentException when the answer isn't a forecast
	 */
	static Weather parse(String json, boolean fahrenheit, long fetchedAt)
	{
		JsonObject root;
		try
		{
			JsonElement e = JsonParser.parseString(json);
			root = e.getAsJsonObject();
		}
		catch (RuntimeException e)
		{
			throw new IllegalArgumentException("Open-Meteo's answer isn't JSON", e);
		}
		if (root.has("error") && root.get("error").getAsBoolean())
		{
			String reason = root.has("reason") ? root.get("reason").getAsString() : "no reason given";
			throw new IllegalArgumentException("Open-Meteo: " + reason);
		}
		JsonObject current = object(root, "current");
		if (current == null || !current.has("temperature_2m"))
		{
			throw new IllegalArgumentException("Open-Meteo's answer has no current weather");
		}
		JsonObject hourly = object(root, "hourly");
		JsonObject quarter = object(root, "minutely_15");
		JsonObject daily = object(root, "daily");
		String[] sunrise = strings(daily, "sunrise");
		String[] sunset = strings(daily, "sunset");
		return new Weather(
			number(current, "temperature_2m", 0),
			(int) number(current, "weather_code", 3),
			number(current, "is_day", 1) != 0,
			number(current, "precipitation", 0),
			numbers(hourly, "temperature_2m", 12),
			ints(numbers(hourly, "precipitation_probability", 12)),
			numbers(quarter, "precipitation", 8),
			numbers(daily, "temperature_2m_min", 7),
			numbers(daily, "temperature_2m_max", 7),
			ints(numbers(daily, "weather_code", 7)),
			time(sunrise.length > 0 ? sunrise[0] : null),
			time(sunset.length > 0 ? sunset[0] : null),
			fahrenheit, fetchedAt);
	}

	private static JsonObject object(JsonObject o, String key)
	{
		JsonElement e = o.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static double number(JsonObject o, String key, double fallback)
	{
		JsonElement e = o == null ? null : o.get(key);
		return e != null && !e.isJsonNull() && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()
			? e.getAsDouble() : fallback;
	}

	/** Up to {@code max} numbers from an array; a missing value (null) becomes NaN. */
	private static double[] numbers(JsonObject o, String key, int max)
	{
		JsonElement e = o == null ? null : o.get(key);
		if (e == null || !e.isJsonArray())
		{
			return new double[0];
		}
		JsonArray a = e.getAsJsonArray();
		double[] out = new double[Math.min(max, a.size())];
		for (int i = 0; i < out.length; i++)
		{
			JsonElement v = a.get(i);
			out[i] = v.isJsonNull() ? Double.NaN : v.getAsDouble();
		}
		return out;
	}

	private static int[] ints(double[] values)
	{
		int[] out = new int[values.length];
		for (int i = 0; i < values.length; i++)
		{
			out[i] = Double.isNaN(values[i]) ? -1 : (int) Math.round(values[i]);
		}
		return out;
	}

	private static String[] strings(JsonObject o, String key)
	{
		JsonElement e = o == null ? null : o.get(key);
		if (e == null || !e.isJsonArray())
		{
			return new String[0];
		}
		JsonArray a = e.getAsJsonArray();
		String[] out = new String[a.size()];
		for (int i = 0; i < out.length; i++)
		{
			out[i] = a.get(i).isJsonNull() ? null : a.get(i).getAsString();
		}
		return out;
	}

	private static LocalDateTime time(String s)
	{
		if (s == null)
		{
			return null;
		}
		try
		{
			return LocalDateTime.parse(s);
		}
		catch (DateTimeParseException e)
		{
			return null;
		}
	}
}
