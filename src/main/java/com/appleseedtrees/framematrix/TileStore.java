package com.appleseedtrees.framematrix;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;

/**
 * Map tiles for the location map, kept the way OpenStreetMap's tile policy asks:
 * only the tiles in view are fetched, nothing ahead of time; each request names
 * the app in its User-Agent and sends no Referer; tiles are kept on disk for as
 * long as the server's Cache-Control or Expires says (7 days when it says
 * nothing) and then checked again with If-None-Match and If-Modified-Since.
 */
final class TileStore implements MapPicker.TileSource
{
	private static final Logger log = Logger.getLogger(TileStore.class.getName());
	static final String USER_AGENT = "Frame-Matrix-Control/" + FrameServer.VERSION
		+ " (+https://github.com/AppleSeedTrees/Frame_Matrix_Control)";
	static final long DEFAULT_KEEP_MS = Duration.ofDays(7).toMillis();
	/** After the server says no (403 or 429), wait this long before asking again. */
	static final long REFUSED_PAUSE_MS = Duration.ofMinutes(10).toMillis();
	private static final int MEMORY_TILES = 300;

	private final String template;
	private final Path dir;
	private final HttpClient http;
	private final ExecutorService workers;
	private final Map<String, BufferedImage> memory = Collections.synchronizedMap(
		new LinkedHashMap<>(64, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest)
			{
				return size() > MEMORY_TILES;
			}
		});
	private final Set<String> pending = Collections.synchronizedSet(new HashSet<>());
	private volatile Set<String> wanted = Set.of();
	private volatile Runnable onLoaded = () -> {};
	private volatile Consumer<String> onStatus = s -> {};
	private volatile long pausedUntil;

	TileStore(String template)
	{
		this(template, defaultDir(template));
	}

	TileStore(String template, Path dir)
	{
		this(template, dir, false);
	}

	/** {@code exact} keeps the address as given, for tests against a local server. */
	TileStore(String template, Path dir, boolean exact)
	{
		this.template = exact ? template : MapTiles.cleanUrl(template);
		this.dir = dir;
		this.http = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_2)
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();
		// Two at a time, like a browser showing one small map.
		this.workers = Executors.newFixedThreadPool(2, r ->
		{
			Thread t = new Thread(r, "map-tiles");
			t.setDaemon(true);
			return t;
		});
	}

	/** Where tiles are kept: the user's cache folder, one folder per tile server. */
	static Path defaultDir(String template)
	{
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		Path base;
		if (os.contains("win") && System.getenv("LOCALAPPDATA") != null)
		{
			base = Paths.get(System.getenv("LOCALAPPDATA"));
		}
		else if (os.contains("mac"))
		{
			base = Paths.get(System.getProperty("user.home"), "Library", "Caches");
		}
		else if (System.getenv("XDG_CACHE_HOME") != null)
		{
			base = Paths.get(System.getenv("XDG_CACHE_HOME"));
		}
		else
		{
			base = Paths.get(System.getProperty("user.home"), ".cache");
		}
		String server = Integer.toHexString(MapTiles.cleanUrl(template).hashCode());
		return base.resolve("frame-matrix-control").resolve("map-tiles").resolve(server);
	}

	@Override
	public void listen(Runnable loaded, Consumer<String> status)
	{
		onLoaded = loaded == null ? () -> {} : loaded;
		onStatus = status == null ? s -> {} : status;
	}

	@Override
	public void want(Set<String> keys)
	{
		wanted = Set.copyOf(keys);
	}

	static String key(int zoom, int x, int y)
	{
		return zoom + "/" + x + "/" + y;
	}

	@Override
	public BufferedImage tile(int zoom, int x, int y)
	{
		String key = key(zoom, x, y);
		BufferedImage img = memory.get(key);
		if (img != null)
		{
			return img;
		}
		if (pending.add(key))
		{
			workers.execute(() -> load(zoom, x, y, key));
		}
		return null;
	}

	private void load(int zoom, int x, int y, String key)
	{
		try
		{
			// Panned away before our turn came: don't fetch a tile nobody is looking at.
			if (!wanted.contains(key))
			{
				return;
			}
			BufferedImage img = fetch(zoom, x, y);
			if (img != null)
			{
				memory.put(key, img);
				onLoaded.run();
			}
		}
		catch (Exception e)
		{
			log.log(Level.FINE, "Tile " + key + " failed", e);
		}
		finally
		{
			pending.remove(key);
		}
	}

	private BufferedImage fetch(int zoom, int x, int y) throws IOException, InterruptedException
	{
		Path png = dir.resolve(Integer.toString(zoom)).resolve(Integer.toString(x)).resolve(y + ".png");
		Path meta = png.resolveSibling(y + ".meta");
		Properties info = readMeta(meta);
		long now = System.currentTimeMillis();
		boolean onDisk = Files.isRegularFile(png);
		long expires = parseLong(info.getProperty("expires"));
		if (onDisk && now < expires)
		{
			return read(png);
		}
		if (now < pausedUntil)
		{
			return onDisk ? read(png) : null;
		}
		HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(MapTiles.url(template, zoom, x, y)))
			.timeout(Duration.ofSeconds(20))
			.header("User-Agent", USER_AGENT)
			.GET();
		if (onDisk)
		{
			String etag = info.getProperty("etag");
			String modified = info.getProperty("modified");
			if (etag != null && !etag.isEmpty())
			{
				req.header("If-None-Match", etag);
			}
			if (modified != null && !modified.isEmpty())
			{
				req.header("If-Modified-Since", modified);
			}
		}
		HttpResponse<byte[]> res;
		try
		{
			res = http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
		}
		catch (IOException e)
		{
			onStatus.accept("Couldn't reach the map server (" + e.getClass().getSimpleName() + ")");
			return onDisk ? read(png) : null;
		}
		int code = res.statusCode();
		if (code == 304 && onDisk)
		{
			info.setProperty("expires", Long.toString(expiry(res.headers(), now)));
			writeMeta(meta, info);
			return read(png);
		}
		if (code == 403 || code == 429)
		{
			pausedUntil = now + REFUSED_PAUSE_MS;
			onStatus.accept("The map server refused tiles (" + code + "); trying again in 10 minutes");
			return onDisk ? read(png) : null;
		}
		if (code != 200)
		{
			onStatus.accept("The map server answered " + code);
			return onDisk ? read(png) : null;
		}
		byte[] body = res.body();
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(body));
		if (img == null)
		{
			return onDisk ? read(png) : null;
		}
		Files.createDirectories(png.getParent());
		Path tmp = png.resolveSibling(y + ".png.tmp");
		Files.write(tmp, body);
		Files.move(tmp, png, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		Properties fresh = new Properties();
		fresh.setProperty("expires", Long.toString(expiry(res.headers(), now)));
		res.headers().firstValue("ETag").ifPresent(v -> fresh.setProperty("etag", v));
		res.headers().firstValue("Last-Modified").ifPresent(v -> fresh.setProperty("modified", v));
		writeMeta(meta, fresh);
		onStatus.accept("");
		return img;
	}

	/**
	 * When a tile stops being fresh: Cache-Control max-age if given, then
	 * Expires, else 7 days. no-cache or no-store means check it next time.
	 */
	static long expiry(HttpHeaders headers, long now)
	{
		Optional<String> cc = headers.firstValue("Cache-Control");
		if (cc.isPresent())
		{
			for (String part : cc.get().toLowerCase(Locale.ROOT).split(","))
			{
				String d = part.trim();
				if (d.equals("no-cache") || d.equals("no-store"))
				{
					return now;
				}
				if (d.startsWith("max-age="))
				{
					long s = parseLong(d.substring("max-age=".length()).trim());
					if (s >= 0)
					{
						return now + s * 1000L;
					}
				}
			}
		}
		Optional<String> exp = headers.firstValue("Expires");
		if (exp.isPresent())
		{
			try
			{
				return ZonedDateTime.parse(exp.get().trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
			}
			catch (Exception e)
			{
				// An Expires we can't read counts as none.
			}
		}
		return now + DEFAULT_KEEP_MS;
	}

	private static long parseLong(String s)
	{
		if (s == null)
		{
			return -1;
		}
		try
		{
			return Long.parseLong(s.trim());
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	private static BufferedImage read(Path png)
	{
		try
		{
			return ImageIO.read(png.toFile());
		}
		catch (IOException e)
		{
			return null;
		}
	}

	private static Properties readMeta(Path meta)
	{
		Properties p = new Properties();
		if (Files.isRegularFile(meta))
		{
			try (InputStream in = Files.newInputStream(meta))
			{
				p.load(in);
			}
			catch (IOException e)
			{
				// No usable notes: the tile gets checked again.
			}
		}
		return p;
	}

	private static void writeMeta(Path meta, Properties p)
	{
		try
		{
			Files.createDirectories(meta.getParent());
			try (OutputStream out = Files.newOutputStream(meta))
			{
				p.store(out, null);
			}
		}
		catch (IOException e)
		{
			log.log(Level.FINE, "Couldn't save tile notes", e);
		}
	}

	@Override
	public void close()
	{
		workers.shutdownNow();
	}
}
