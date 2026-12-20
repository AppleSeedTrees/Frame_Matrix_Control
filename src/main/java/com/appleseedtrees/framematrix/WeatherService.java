package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reads the forecast from Open-Meteo (https://open-meteo.com/, free for
 * non-commercial use, no key) every 15 minutes, but only while a module shows
 * the weather or a sun clock and the user has typed where they are. Nothing is
 * sent anywhere until then. The place is rounded to about a kilometre.
 */
public final class WeatherService implements AutoCloseable
{
	private static final Logger log = Logger.getLogger(WeatherService.class.getName());

	/** How often a new forecast is read. */
	static final long REFRESH_MS = 15 * 60_000L;
	/** After a failed read, wait this long before trying again. */
	static final long RETRY_MS = 5 * 60_000L;
	/** A forecast older than this is no longer shown. */
	static final long STALE_MS = 3 * 60 * 60_000L;
	/** How often the service checks whether it should read. */
	static final long CHECK_MS = 30_000L;

	/** Fetches a URL's body; swapped out in tests. */
	interface Fetcher
	{
		String get(String url) throws IOException, InterruptedException;
	}

	private final Supplier<double[]> place;
	private final BooleanSupplier fahrenheit;
	private final LongSupplier clock;
	private final Fetcher fetcher;
	private volatile BooleanSupplier wanted = () -> false;
	private ScheduledExecutorService poller;

	private volatile Weather latest;
	private volatile String latestKey;
	private volatile String status = "Weather: not needed yet";
	private long nextTryAt;

	/**
	 * @param place      {latitude, longitude}; NaN while the user hasn't typed them
	 * @param fahrenheit whether to ask for degrees Fahrenheit
	 */
	public WeatherService(Supplier<double[]> place, BooleanSupplier fahrenheit, LongSupplier clock)
	{
		this(place, fahrenheit, clock, httpFetcher());
	}

	WeatherService(Supplier<double[]> place, BooleanSupplier fahrenheit, LongSupplier clock, Fetcher fetcher)
	{
		this.place = place;
		this.fahrenheit = fahrenheit;
		this.clock = clock;
		this.fetcher = fetcher;
	}

	/** Read the forecast only while this says something shows the weather or a sun clock. */
	public void setWanted(BooleanSupplier wanted)
	{
		this.wanted = wanted;
	}

	public void start()
	{
		poller = Executors.newSingleThreadScheduledExecutor(r ->
		{
			Thread t = new Thread(r, "weather");
			t.setDaemon(true);
			return t;
		});
		poller.scheduleWithFixedDelay(this::check, 2, CHECK_MS / 1000, TimeUnit.SECONDS);
	}

	/** Ask again straight away, such as after the place or unit changed. */
	public void refreshSoon()
	{
		nextTryAt = 0;
		if (poller != null)
		{
			poller.execute(this::check);
		}
	}

	/** The newest forecast, or null when there is none younger than three hours. */
	public Weather latest()
	{
		Weather w = latest;
		return w != null && clock.getAsLong() - w.fetchedAt() < STALE_MS ? w : null;
	}

	/** A line for the window about the forecast. */
	public String status()
	{
		return status;
	}

	/** One look: read a new forecast if one is wanted, due and possible. */
	synchronized void check()
	{
		try
		{
			if (!wanted.getAsBoolean())
			{
				return;
			}
			double[] p = place.get();
			if (p == null || !Double.isFinite(p[0]) || !Double.isFinite(p[1]))
			{
				status = "Weather: type your latitude and longitude to see it";
				return;
			}
			boolean f = fahrenheit.getAsBoolean();
			String url = url(p[0], p[1], f);
			long now = clock.getAsLong();
			boolean fresh = latest != null && url.equals(latestKey) && now - latest.fetchedAt() < REFRESH_MS;
			if (fresh || now < nextTryAt && url.equals(latestKey))
			{
				return;
			}
			try
			{
				latest = Weather.parse(fetcher.get(url), f, now);
				latestKey = url;
				status = "Weather data by Open-Meteo.com, read at " + java.time.LocalTime.now().withNano(0).withSecond(0);
			}
			catch (IOException | IllegalArgumentException e)
			{
				latestKey = url;
				nextTryAt = now + RETRY_MS;
				status = "Weather: couldn't reach Open-Meteo (" + e.getMessage() + "), trying again in 5 minutes";
				log.log(Level.FINE, "Weather read failed", e);
			}
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
		catch (RuntimeException e)
		{
			log.log(Level.WARNING, "Weather check failed", e);
		}
	}

	/** The forecast request. The place is rounded to two decimals, about a kilometre. */
	static String url(double latitude, double longitude, boolean fahrenheit)
	{
		return String.format(Locale.ROOT,
			"https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
				+ "&current=temperature_2m,weather_code,is_day,precipitation"
				+ "&hourly=temperature_2m,precipitation_probability&forecast_hours=12"
				+ "&minutely_15=precipitation&forecast_minutely_15=8"
				+ "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&forecast_days=7"
				+ "&timezone=auto%s",
			latitude, longitude, fahrenheit ? "&temperature_unit=fahrenheit" : "");
	}

	private static Fetcher httpFetcher()
	{
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		return url ->
		{
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Frame-Matrix-Control")
				.GET()
				.build();
			HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200 && response.statusCode() != 400)
			{
				throw new IOException("HTTP " + response.statusCode());
			}
			return response.body();
		};
	}

	@Override
	public void close()
	{
		if (poller != null)
		{
			poller.shutdownNow();
		}
	}
}
