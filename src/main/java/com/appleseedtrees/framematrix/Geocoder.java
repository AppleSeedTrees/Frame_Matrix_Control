package com.appleseedtrees.framematrix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds a place by name with Open-Meteo's geocoding search, so the user can
 * type a town instead of a latitude and longitude. Only the typed name is sent,
 * and only when the user presses Search.
 */
final class Geocoder
{
	/** A place the search found. */
	record Place(String name, String region, String country, double latitude, double longitude)
	{
		/** Such as "Geneva, Geneva, Switzerland", without empty parts or repeats. */
		String label()
		{
			StringBuilder b = new StringBuilder(name);
			if (region != null && !region.isBlank() && !region.equals(name))
			{
				b.append(", ").append(region);
			}
			if (country != null && !country.isBlank())
			{
				b.append(", ").append(country);
			}
			return b.toString();
		}

		@Override
		public String toString()
		{
			return label();
		}
	}

	private Geocoder()
	{
	}

	static String url(String name)
	{
		return "https://geocoding-api.open-meteo.com/v1/search?count=5&language=en&format=json&name="
			+ URLEncoder.encode(name.trim(), StandardCharsets.UTF_8);
	}

	/** Places Open-Meteo's answer lists; none when it found nothing. */
	static List<Place> parse(String json)
	{
		List<Place> out = new ArrayList<>();
		JsonElement root;
		try
		{
			root = JsonParser.parseString(json);
		}
		catch (RuntimeException e)
		{
			throw new IllegalArgumentException("Open-Meteo's answer isn't JSON", e);
		}
		if (!root.isJsonObject() || !root.getAsJsonObject().has("results"))
		{
			return out;
		}
		JsonArray results = root.getAsJsonObject().getAsJsonArray("results");
		for (JsonElement e : results)
		{
			JsonObject o = e.getAsJsonObject();
			if (!o.has("latitude") || !o.has("longitude") || !o.has("name"))
			{
				continue;
			}
			out.add(new Place(o.get("name").getAsString(), text(o, "admin1"), text(o, "country"),
				o.get("latitude").getAsDouble(), o.get("longitude").getAsDouble()));
		}
		return out;
	}

	private static String text(JsonObject o, String key)
	{
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	/** Search now; call off the Swing thread. */
	static List<Place> search(String name) throws IOException, InterruptedException
	{
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		HttpRequest request = HttpRequest.newBuilder(URI.create(url(name)))
			.timeout(Duration.ofSeconds(15))
			.header("User-Agent", "Frame-Matrix-Control")
			.GET()
			.build();
		HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200)
		{
			throw new IOException("HTTP " + response.statusCode());
		}
		return parse(response.body());
	}
}
