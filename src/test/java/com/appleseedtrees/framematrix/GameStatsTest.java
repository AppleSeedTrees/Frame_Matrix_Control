package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class GameStatsTest
{
	/** Shaped like the ESP32 XP Tracker plugin's /update reply. */
	static final String SAMPLE = "{\"player\":\"Someone\",\"logged_in\":true,\"active_skill\":\"Woodcutting\","
		+ "\"timestamp\":1,\"skills\":{"
		+ "\"Hitpoints\":{\"xp\":100000,\"level\":70,\"boosted_level\":35,\"xp_hr\":0,\"progress_percent\":12.5},"
		+ "\"Prayer\":{\"xp\":50000,\"level\":52,\"boosted_level\":52,\"progress_percent\":40.0},"
		+ "\"Woodcutting\":{\"xp\":900000,\"level\":70,\"boosted_level\":70,\"progress_percent\":63.2}}}";

	@Test
	public void readsHitpointsPrayerAndXp()
	{
		Map<Metric, Reading> r = GameStats.parse(SAMPLE);
		Reading hp = r.get(Metric.HITPOINTS);
		assertTrue(hp.available);
		assertEquals(0.5, hp.fraction, 1e-9);
		assertEquals(35, hp.digits);
		assertEquals("Hitpoints 35 of 70", hp.text);
		assertEquals(1.0, r.get(Metric.PRAYER).fraction, 1e-9);
		Reading xp = r.get(Metric.XP);
		assertEquals(0.632, xp.fraction, 1e-9);
		assertEquals(63, xp.digits);
		assertEquals("Woodcutting 63.2 % to level 71", xp.text);
	}

	@Test
	public void loggedOutIgnoredAndBrokenRepliesShowDashes()
	{
		Reading empty = GameStats.parse("{}").get(Metric.HITPOINTS);
		assertFalse(empty.available);
		// The plugin sends "{}" until it sees a log-in, so say how to wake it.
		assertTrue(empty.text.contains("log out and back in"));
		assertFalse(GameStats.parse("not json").get(Metric.XP).available);
		String noXpYet = SAMPLE.replace("\"active_skill\":\"Woodcutting\"", "\"active_skill\":null");
		assertFalse(GameStats.parse(noXpYet).get(Metric.XP).available);
		String prayerIgnored = SAMPLE.replace("\"Prayer\":", "\"Ignored\":");
		Reading prayer = GameStats.parse(prayerIgnored).get(Metric.PRAYER);
		assertFalse(prayer.available);
		assertTrue(prayer.text.contains("Ignored Skills"));
	}

	@Test
	public void pollsThePluginAndGoesStaleWhenItStops() throws Exception
	{
		HttpServer plugin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicReference<String> body = new AtomicReference<>(SAMPLE);
		plugin.createContext("/update", ex ->
		{
			byte[] b = body.get().getBytes(StandardCharsets.UTF_8);
			ex.sendResponseHeaders(200, b.length);
			ex.getResponseBody().write(b);
			ex.close();
		});
		plugin.start();
		AtomicLong now = new AtomicLong(1_000_000);
		GameStats game = new GameStats(() -> plugin.getAddress().getPort(), now::get);
		try
		{
			game.start();
			long deadline = System.currentTimeMillis() + 5000;
			while (!game.read(Metric.HITPOINTS).available && System.currentTimeMillis() < deadline)
			{
				Thread.sleep(20);
			}
			assertEquals(35, game.read(Metric.HITPOINTS).digits);
			assertTrue(game.status().contains("connected"));

			plugin.stop(0);
			now.addAndGet(GameStats.STALE_MS + 1);
			assertFalse(game.read(Metric.HITPOINTS).available);
			assertTrue(game.status().contains("not found"));
		}
		finally
		{
			game.close();
			plugin.stop(0);
		}
	}

	@Test
	public void portIsSaved() throws Exception
	{
		Path dir = Files.createTempDirectory("fmc");
		Path file = dir.resolve("settings.properties");
		Settings s = new Settings(file);
		assertEquals(Settings.DEFAULT_GAME_PORT, s.gamePort());
		s.setGamePort(8181);
		assertEquals(8181, new Settings(file).gamePort());
	}

	@Test
	public void gameReadingsAreChoicesEverywhere()
	{
		assertEquals(Metric.HITPOINTS, Source.HITPOINTS.metric());
		assertEquals(Metric.XP, Source.XP.metric());
		assertTrue(Metric.PRAYER.isGame());
		assertFalse(Metric.CPU.isGame());
		assertEquals("HP 35", Metric.HITPOINTS.brief(GameStats.parse(SAMPLE).get(Metric.HITPOINTS)));
		assertEquals("XP 63 %", Metric.XP.brief(GameStats.parse(SAMPLE).get(Metric.XP)));
	}

	@Test
	public void skillXpReadsEachSkillsTotalAndNothingWhenLoggedOut()
	{
		Map<String, Long> xp = GameStats.skillXp(SAMPLE);
		assertEquals(3, xp.size());
		assertEquals(900000L, (long) xp.get("Woodcutting"));
		assertTrue(GameStats.skillXp(SAMPLE.replace("\"logged_in\":true", "\"logged_in\":false")).isEmpty());
		assertTrue(GameStats.skillXp("not json").isEmpty());
	}

	@Test
	public void runeliteIsAskedOnlyWhenWantedAndLessOftenWhileMissing()
	{
		AtomicLong now = new AtomicLong(1_000_000);
		boolean[] wanted = {false};
		GameStats game = new GameStats(() -> 8080, now::get);
		game.setWanted(() -> wanted[0]);
		assertFalse(game.shouldPoll());
		assertTrue(game.status().contains("not checked"));
		wanted[0] = true;
		assertTrue(game.shouldPoll());
		// Not found: the next tries wait SEARCH_MS rather than one game tick.
		now.addAndGet(GameStats.POLL_MS);
		assertFalse(game.shouldPoll());
		now.addAndGet(GameStats.SEARCH_MS);
		assertTrue(game.shouldPoll());
	}
}
