package com.appleseedtrees.framematrix;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Game readings from the "ESP32 XP Tracker" RuneLite plugin (on the Plugin Hub).
 * That plugin serves its numbers as JSON at {@code http://<pc>:<port>/update},
 * updated every game tick; this polls it at the same pace, on this computer only.
 *
 * <p>A stopgap until the Frame Matrix plugin is on the Hub: it gives hitpoints,
 * prayer and XP, but not run energy or special attack.
 */
public final class GameStats implements AutoCloseable
{
	/** One game tick. */
	static final long POLL_MS = 600;
	/** While the plugin isn't answering, look for it this often instead of every game tick. */
	static final long SEARCH_MS = 5000;
	/** Readings older than this are shown as "--", so a closed RuneLite doesn't freeze the bars. */
	static final long STALE_MS = 3000;
	/**
	 * The plugin answers "{}" until it sees a log-in. It only notices one as it happens, so if it was
	 * turned on while already in the game it stays empty until the player logs out and back in.
	 */
	static final String NO_GAME_DATA = "No game data: log out and back in to RuneLite";

	private final IntSupplier port;
	private final LongSupplier clock;
	private final HttpClient http = HttpClient.newBuilder()
		.connectTimeout(Duration.ofMillis(400))
		.version(HttpClient.Version.HTTP_1_1)
		.build();
	private ScheduledExecutorService poller;

	private volatile Map<Metric, Reading> readings = notRunning(8080);
	private volatile long updatedAt;
	private volatile String status = "Looking for the ESP32 XP Tracker plugin";
	private final GameAlerts.XpTracker drops = new GameAlerts.XpTracker();
	private volatile GameAlerts.XpDrop lastDrop;
	/** Whether anything shows RuneLite readings, drops or warnings; when nothing does, RuneLite isn't asked. */
	private volatile BooleanSupplier wanted = () -> true;
	private long lastTryAt = Long.MIN_VALUE / 2;

	public GameStats(IntSupplier port, LongSupplier clock)
	{
		this.port = port;
		this.clock = clock;
	}

	/** Ask RuneLite only while this says something uses its readings. */
	public void setWanted(BooleanSupplier wanted)
	{
		this.wanted = wanted;
	}

	public void start()
	{
		poller = Executors.newSingleThreadScheduledExecutor(r ->
		{
			Thread t = new Thread(r, "runelite-poll");
			t.setDaemon(true);
			return t;
		});
		poller.scheduleWithFixedDelay(this::poll, 0, POLL_MS, TimeUnit.MILLISECONDS);
	}

	public Reading read(Metric metric)
	{
		if (clock.getAsLong() - updatedAt > STALE_MS)
		{
			return notRunning(port.getAsInt()).get(metric);
		}
		return readings.getOrDefault(metric, Reading.NONE);
	}

	/** The latest XP gain, or null before the first. The compositor shows it for a couple of seconds. */
	public GameAlerts.XpDrop lastDrop()
	{
		return lastDrop;
	}

	/** One line for the window, such as "Connected to RuneLite on port 8080". */
	public String status()
	{
		if (!wanted.getAsBoolean())
		{
			return "RuneLite: not checked while nothing shows OSRS readings, XP drops or warnings";
		}
		return clock.getAsLong() - updatedAt > STALE_MS
			? "RuneLite: ESP32 XP Tracker plugin not found on port " + port.getAsInt()
			: status;
	}

	/**
	 * Whether this game tick should ask the plugin: only when something uses the
	 * readings, and while it isn't answering, only every {@link #SEARCH_MS}.
	 * Package-private for tests.
	 */
	boolean shouldPoll()
	{
		if (!wanted.getAsBoolean())
		{
			return false;
		}
		long now = clock.getAsLong();
		boolean connected = now - updatedAt <= STALE_MS;
		if (!connected && now - lastTryAt < SEARCH_MS)
		{
			return false;
		}
		lastTryAt = now;
		return true;
	}

	private void poll()
	{
		if (!shouldPoll())
		{
			return;
		}
		int p = port.getAsInt();
		try
		{
			HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + p + "/update"))
				.timeout(Duration.ofMillis(800))
				.GET()
				.build();
			HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200)
			{
				return;
			}
			Map<Metric, Reading> next = parse(response.body());
			long now = clock.getAsLong();
			// After a gap (RuneLite closed, another account), start counting afresh rather than show one huge drop.
			if (now - updatedAt > STALE_MS)
			{
				drops.update(null, now);
			}
			GameAlerts.XpDrop drop = drops.update(skillXp(response.body()), now);
			if (drop != null)
			{
				lastDrop = drop;
			}
			readings = next;
			updatedAt = now;
			status = next.get(Metric.HITPOINTS).available || next.get(Metric.XP).available
				? "RuneLite: connected on port " + p
				: "RuneLite: plugin found on port " + p + ", but it has no game data yet. Log out and back in to wake it.";
		}
		catch (Exception e)
		{
			// Not running, wrong port or not answering: keep the last readings until they go stale.
			if (e instanceof InterruptedException)
			{
				Thread.currentThread().interrupt();
			}
		}
	}

	/** Readings from one /update reply. Package-private for tests. */
	static Map<Metric, Reading> parse(String json)
	{
		Map<Metric, Reading> out = new EnumMap<>(Metric.class);
		JsonObject root;
		try
		{
			JsonElement e = JsonParser.parseString(json);
			root = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
		}
		catch (JsonParseException e)
		{
			root = new JsonObject();
		}
		boolean loggedIn = root.has("logged_in") && root.get("logged_in").getAsBoolean();
		JsonObject skills = root.has("skills") && root.get("skills").isJsonObject() ? root.getAsJsonObject("skills") : null;
		if (!loggedIn || skills == null)
		{
			for (Metric m : Metric.values())
			{
				if (m.isGame())
				{
					out.put(m, Reading.unavailable(NO_GAME_DATA));
				}
			}
			return out;
		}
		out.put(Metric.HITPOINTS, current(skills, "Hitpoints"));
		out.put(Metric.PRAYER, current(skills, "Prayer"));
		out.put(Metric.XP, xp(root, skills));
		return out;
	}

	/** Each skill's total XP from one /update reply, or an empty map when logged out. Package-private for tests. */
	static Map<String, Long> skillXp(String json)
	{
		Map<String, Long> out = new java.util.HashMap<>();
		try
		{
			JsonElement e = JsonParser.parseString(json);
			if (!e.isJsonObject())
			{
				return out;
			}
			JsonObject root = e.getAsJsonObject();
			boolean loggedIn = root.has("logged_in") && root.get("logged_in").getAsBoolean();
			if (!loggedIn || !root.has("skills") || !root.get("skills").isJsonObject())
			{
				return out;
			}
			for (Map.Entry<String, JsonElement> s : root.getAsJsonObject("skills").entrySet())
			{
				if (s.getValue().isJsonObject() && s.getValue().getAsJsonObject().has("xp"))
				{
					out.put(s.getKey(), s.getValue().getAsJsonObject().get("xp").getAsLong());
				}
			}
		}
		catch (RuntimeException e)
		{
			out.clear();
		}
		return out;
	}

	/** Hitpoints or prayer: the current (boosted) level against the real level. */
	private static Reading current(JsonObject skills, String name)
	{
		JsonObject s = skill(skills, name);
		if (s == null)
		{
			return Reading.unavailable(name + " is ticked under Ignored Skills in the plugin");
		}
		int level = number(s, "level");
		int now = number(s, "boosted_level");
		if (level <= 0)
		{
			return Reading.unavailable(name + ": no reading");
		}
		return new Reading(now / (double) level, now, name + " " + now + " of " + level, true);
	}

	/** Progress to the next level in the skill that last gained XP. */
	private static Reading xp(JsonObject root, JsonObject skills)
	{
		JsonElement active = root.get("active_skill");
		if (active == null || active.isJsonNull())
		{
			return Reading.unavailable("Gain some XP to pick the skill");
		}
		String name = active.getAsString();
		JsonObject s = skill(skills, name);
		if (s == null)
		{
			return Reading.unavailable(name + ": no reading");
		}
		double percent = s.has("progress_percent") ? s.get("progress_percent").getAsDouble() : 0;
		int level = number(s, "level");
		String text = level >= 99
			? name + " level 99"
			: String.format("%s %.1f %% to level %d", name, percent, level + 1);
		return new Reading(percent / 100.0, (int) Math.floor(Math.min(99, percent)), text, true);
	}

	private static JsonObject skill(JsonObject skills, String name)
	{
		JsonElement e = skills.get(name);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static int number(JsonObject o, String key)
	{
		try
		{
			return o.has(key) ? o.get(key).getAsInt() : 0;
		}
		catch (RuntimeException e)
		{
			return 0;
		}
	}

	private static Map<Metric, Reading> notRunning(int port)
	{
		Map<Metric, Reading> out = new EnumMap<>(Metric.class);
		for (Metric m : Metric.values())
		{
			if (m.isGame())
			{
				out.put(m, Reading.unavailable("ESP32 XP Tracker plugin not found on port " + port));
			}
		}
		return out;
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
