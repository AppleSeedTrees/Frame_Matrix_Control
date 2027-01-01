package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpHeaders;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import org.junit.Test;

public class MapTest
{
	@Test
	public void aPlaceAndItsPixelsRoundTrip()
	{
		for (int z = 2; z <= 18; z += 4)
		{
			double x = MapTiles.x(-0.1278, z);
			double y = MapTiles.y(51.5074, z);
			assertEquals(-0.1278, MapTiles.lon(x, z), 1e-9);
			assertEquals(51.5074, MapTiles.lat(y, z), 1e-9);
		}
	}

	@Test
	public void tileNumbersMatchTheWebMap()
	{
		// Zoom 0 is one tile; the middle of zoom 1 is where the equator meets Greenwich.
		assertEquals(128.0, MapTiles.x(0, 0), 1e-9);
		assertEquals(128.0, MapTiles.y(0, 0), 1e-9);
		assertEquals(256.0, MapTiles.x(0, 1), 1e-9);
		// London at zoom 10 is tile 511/340, as OpenStreetMap numbers it.
		assertEquals(511, (int) Math.floor(MapTiles.x(-0.1278, 10) / 256));
		assertEquals(340, (int) Math.floor(MapTiles.y(51.5074, 10) / 256));
	}

	@Test
	public void columnsWrapAndRowsStopAtTheEdge()
	{
		assertEquals(0, MapTiles.wrap(4, 2));
		assertEquals(3, MapTiles.wrap(-1, 2));
		assertTrue(MapTiles.onMap(0, 2));
		assertFalse(MapTiles.onMap(4, 2));
		assertFalse(MapTiles.onMap(-1, 2));
		assertEquals(-179.0, MapTiles.lon(MapTiles.x(181, 5), 5), 1e-9);
	}

	@Test
	public void onlyAnHttpsTileAddressWithAllThreePartsIsKept()
	{
		assertEquals(MapTiles.DEFAULT_URL, MapTiles.cleanUrl(null));
		assertEquals(MapTiles.DEFAULT_URL, MapTiles.cleanUrl("http://tile.example.org/{z}/{x}/{y}.png"));
		assertEquals(MapTiles.DEFAULT_URL, MapTiles.cleanUrl("https://tile.example.org/{z}/{x}.png"));
		assertEquals("https://t.example.org/{z}/{x}/{y}.png", MapTiles.cleanUrl(" https://t.example.org/{z}/{x}/{y}.png "));
		assertEquals("https://t.example.org/3/4/5.png", MapTiles.url("https://t.example.org/{z}/{x}/{y}.png", 3, 4, 5));
	}

	@Test
	public void tilesKeepAsLongAsTheServerSaysOrAWeek()
	{
		long now = 1_000_000L;
		assertEquals(now + 3600_000L, TileStore.expiry(headers(Map.of("Cache-Control", List.of("public, max-age=3600"))), now));
		assertEquals(now, TileStore.expiry(headers(Map.of("Cache-Control", List.of("no-cache"))), now));
		assertEquals(now + TileStore.DEFAULT_KEEP_MS, TileStore.expiry(headers(Map.of()), now));
		long expires = TileStore.expiry(headers(Map.of("Expires", List.of("Wed, 21 Oct 2026 07:28:00 GMT"))), now);
		assertEquals(java.time.Instant.parse("2026-10-21T07:28:00Z").toEpochMilli(), expires);
		assertEquals(now + TileStore.DEFAULT_KEEP_MS,
			TileStore.expiry(headers(Map.of("Expires", List.of("not a date"))), now));
	}

	@Test
	public void theUserAgentNamesTheAppAndItsPage()
	{
		assertTrue(TileStore.USER_AGENT.startsWith("Frame-Matrix-Control/"));
		assertTrue(TileStore.USER_AGENT.contains("https://github.com/AppleSeedTrees/Frame_Matrix_Control"));
	}

	@Test
	public void tilesAreAskedForOnceThenCheckedWithTheirEtag() throws Exception
	{
		List<String> agents = new CopyOnWriteArrayList<>();
		List<String> referers = new CopyOnWriteArrayList<>();
		List<String> etagsSent = new CopyOnWriteArrayList<>();
		byte[] png = png();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", ex ->
		{
			agents.add(ex.getRequestHeaders().getFirst("User-Agent"));
			referers.add(String.valueOf(ex.getRequestHeaders().getFirst("Referer")));
			String sent = ex.getRequestHeaders().getFirst("If-None-Match");
			etagsSent.add(String.valueOf(sent));
			ex.getResponseHeaders().add("ETag", "\"v1\"");
			// Stale at once, so the next look checks again.
			ex.getResponseHeaders().add("Cache-Control", "max-age=0");
			if ("\"v1\"".equals(sent))
			{
				ex.sendResponseHeaders(304, -1);
			}
			else
			{
				ex.sendResponseHeaders(200, png.length);
				ex.getResponseBody().write(png);
			}
			ex.close();
		});
		server.start();
		Path dir = Files.createTempDirectory("tiles");
		String template = "http://127.0.0.1:" + server.getAddress().getPort() + "/{z}/{x}/{y}.png";
		try (TileStore store = new TileStore(template, dir, true))
		{
			CountDownLatch first = new CountDownLatch(1);
			store.listen(first::countDown, s -> {});
			store.want(Set.of(TileStore.key(3, 4, 2)));
			assertNull(store.tile(3, 4, 2));
			assertTrue(first.await(10, TimeUnit.SECONDS));
			assertNotNull(store.tile(3, 4, 2));
			assertTrue(Files.isRegularFile(dir.resolve("3/4/2.png")));

			// A new store (like the next start) finds it on disk, stale, and asks with its ETag.
			try (TileStore again = new TileStore(template, dir, true))
			{
				CountDownLatch second = new CountDownLatch(1);
				again.listen(second::countDown, s -> {});
				again.want(Set.of(TileStore.key(3, 4, 2)));
				assertNull(again.tile(3, 4, 2));
				assertTrue(second.await(10, TimeUnit.SECONDS));
				assertNotNull(again.tile(3, 4, 2));
			}
		}
		finally
		{
			server.stop(0);
		}
		assertEquals(2, agents.size());
		for (String a : agents)
		{
			assertEquals(TileStore.USER_AGENT, a);
		}
		for (String r : referers)
		{
			assertEquals("null", r);
		}
		assertEquals("null", etagsSent.get(0));
		assertEquals("\"v1\"", etagsSent.get(1));
	}

	@Test
	public void aFreshTileOnDiskIsNotAskedForAgain() throws Exception
	{
		List<String> hits = new CopyOnWriteArrayList<>();
		byte[] png = png();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", ex ->
		{
			hits.add(ex.getRequestURI().getPath());
			ex.getResponseHeaders().add("Cache-Control", "max-age=86400");
			ex.sendResponseHeaders(200, png.length);
			ex.getResponseBody().write(png);
			ex.close();
		});
		server.start();
		Path dir = Files.createTempDirectory("tiles");
		String template = "http://127.0.0.1:" + server.getAddress().getPort() + "/{z}/{x}/{y}.png";
		try
		{
			for (int round = 0; round < 2; round++)
			{
				try (TileStore store = new TileStore(template, dir, true))
				{
					CountDownLatch loaded = new CountDownLatch(1);
					store.listen(loaded::countDown, s -> {});
					store.want(Set.of(TileStore.key(5, 1, 1)));
					store.tile(5, 1, 1);
					assertTrue(loaded.await(10, TimeUnit.SECONDS));
				}
			}
		}
		finally
		{
			server.stop(0);
		}
		assertEquals(List.of("/5/1/1.png"), hits);
	}

	@Test
	public void aTileNoLongerInViewIsNotFetched() throws Exception
	{
		List<String> hits = new CopyOnWriteArrayList<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", ex ->
		{
			hits.add(ex.getRequestURI().getPath());
			ex.sendResponseHeaders(404, -1);
			ex.close();
		});
		server.start();
		Path dir = Files.createTempDirectory("tiles");
		String template = "http://127.0.0.1:" + server.getAddress().getPort() + "/{z}/{x}/{y}.png";
		try (TileStore store = new TileStore(template, dir, true))
		{
			store.want(Set.of());
			store.tile(7, 1, 1);
			Thread.sleep(500);
		}
		finally
		{
			server.stop(0);
		}
		assertTrue(hits.isEmpty());
	}

	@Test
	public void aClickPutsThePinWhereYouClicked()
	{
		FakeTiles tiles = new FakeTiles();
		MapPicker map = new MapPicker(tiles);
		map.setSize(400, 200);
		map.centerOn(51.5074, -0.1278, 10);
		List<double[]> picks = new ArrayList<>();
		map.onPick(picks::add);
		map.pickAt(200, 100);
		assertEquals(1, picks.size());
		assertEquals(51.5074, picks.get(0)[0], 1e-3);
		assertEquals(-0.1278, picks.get(0)[1], 1e-3);
		// Rounded to four places, about 10 m.
		assertEquals(picks.get(0)[0], MapTiles.round(picks.get(0)[0]), 0);
		Point p = map.markerPoint();
		assertEquals(200, p.x, 1);
		assertEquals(100, p.y, 1);
		map.pickAt(300, 100);
		assertTrue(picks.get(1)[1] > picks.get(0)[1]);
	}

	@Test
	public void zoomingKeepsTheSpotUnderTheMouse()
	{
		MapPicker map = new MapPicker(new FakeTiles());
		map.setSize(400, 200);
		map.centerOn(48.85, 2.35, 8);
		double[] before = map.latLonAt(320, 40);
		map.zoomAround(1, 320, 40);
		assertEquals(9, map.zoom());
		double[] after = map.latLonAt(320, 40);
		assertEquals(before[0], after[0], 1e-6);
		assertEquals(before[1], after[1], 1e-6);
		map.zoomAround(100, 0, 0);
		assertEquals(MapTiles.MAX_ZOOM, map.zoom());
	}

	@Test
	public void settingThePinMovesTheMapToIt()
	{
		MapPicker map = new MapPicker(new FakeTiles());
		map.setSize(400, 200);
		map.setMarker(51.5, -0.12, true);
		Point p = map.markerPoint();
		assertEquals(200, p.x, 1);
		assertEquals(100, p.y, 1);
		map.setMarker(Double.NaN, Double.NaN, false);
		assertNull(map.markerPoint());
	}

	@Test
	public void theMapAsksOnlyForTheTilesInView()
	{
		FakeTiles tiles = new FakeTiles();
		MapPicker map = new MapPicker(tiles);
		map.setSize(400, 200);
		map.centerOn(51.5074, -0.1278, 10);
		BufferedImage img = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
		map.paint(img.getGraphics());
		// 400 x 200 pixels cover at most 3 x 2 tiles of 256.
		assertTrue(tiles.wanted.size() <= 6);
		assertTrue(tiles.wanted.contains("10/511/340"));
		assertEquals(tiles.wanted, new HashSet<>(tiles.asked));
	}

	@Test
	public void theCreditIsInTheBottomRightCorner()
	{
		MapPicker map = new MapPicker(new FakeTiles());
		map.setSize(400, 200);
		map.centerOn(0, 0, 3);
		BufferedImage img = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB);
		map.paint(img.getGraphics());
		assertTrue(map.onCredit(396, 196));
		assertFalse(map.onCredit(10, 10));
		assertEquals("\u00A9 OpenStreetMap contributors", MapPicker.ATTRIBUTION);
	}

	@Test
	public void theTileAddressIsOpenStreetMapsUnlessTheSettingsSayOtherwise() throws Exception
	{
		Path file = Files.createTempFile("settings", ".properties");
		Files.writeString(file, "");
		assertEquals(MapTiles.DEFAULT_URL, new Settings(file).mapTiles());
		Files.writeString(file, "map.tiles=https://tiles.example.org/{z}/{x}/{y}.png\n");
		assertEquals("https://tiles.example.org/{z}/{x}/{y}.png", new Settings(file).mapTiles());
		Files.writeString(file, "map.tiles=http://tiles.example.org/{z}/{x}/{y}.png\n");
		assertEquals(MapTiles.DEFAULT_URL, new Settings(file).mapTiles());
	}

	private static HttpHeaders headers(Map<String, List<String>> map)
	{
		return HttpHeaders.of(map, (a, b) -> true);
	}

	private static byte[] png() throws Exception
	{
		BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private static final class FakeTiles implements MapPicker.TileSource
	{
		final Set<String> wanted = new HashSet<>();
		final List<String> asked = new ArrayList<>();

		@Override
		public BufferedImage tile(int zoom, int x, int y)
		{
			asked.add(TileStore.key(zoom, x, y));
			return null;
		}

		@Override
		public void want(Set<String> keys)
		{
			wanted.clear();
			wanted.addAll(keys);
			asked.clear();
		}

		@Override
		public void listen(Runnable loaded, Consumer<String> status)
		{
		}

		@Override
		public void close()
		{
		}
	}
}
