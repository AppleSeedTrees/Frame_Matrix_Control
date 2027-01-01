package com.appleseedtrees.framematrix;

import java.util.Locale;

/**
 * The sums behind a web map: where a latitude and longitude fall in the
 * world's 256-pixel tiles at a zoom level, and back again. Zoom 0 is the whole
 * world in one tile; each step doubles it.
 */
final class MapTiles
{
	/** OpenStreetMap's own tiles. Their policy asks apps not to hard-code it, so map.tiles can change it. */
	static final String DEFAULT_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
	static final int TILE = 256;
	static final int MIN_ZOOM = 2;
	static final int MAX_ZOOM = 18;
	/** The web map's square stops here, north and south. */
	static final double MAX_LAT = 85.05112878;

	private MapTiles()
	{
	}

	/** The world's width in pixels at {@code zoom}. */
	static double worldSize(int zoom)
	{
		return TILE * Math.pow(2, zoom);
	}

	/** Pixels from the world's west edge. */
	static double x(double lon, int zoom)
	{
		return (lon + 180.0) / 360.0 * worldSize(zoom);
	}

	/** Pixels from the world's north edge. */
	static double y(double lat, int zoom)
	{
		double l = Math.toRadians(Math.max(-MAX_LAT, Math.min(MAX_LAT, lat)));
		return (1 - Math.log(Math.tan(l) + 1 / Math.cos(l)) / Math.PI) / 2 * worldSize(zoom);
	}

	/** The longitude at pixel {@code x}, wrapped into -180 to 180. */
	static double lon(double x, int zoom)
	{
		double lon = x / worldSize(zoom) * 360.0 - 180.0;
		lon = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
		return lon;
	}

	/** The latitude at pixel {@code y}, held inside the map. */
	static double lat(double y, int zoom)
	{
		double size = worldSize(zoom);
		double yy = Math.max(0, Math.min(size, y));
		double n = Math.PI - 2 * Math.PI * yy / size;
		return Math.toDegrees(Math.atan(Math.sinh(n)));
	}

	static int clampZoom(int zoom)
	{
		return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
	}

	/** A tile's column wrapped round the world, so panning past the date line keeps going. */
	static int wrap(int tileX, int zoom)
	{
		int n = 1 << zoom;
		return ((tileX % n) + n) % n;
	}

	/** Whether a tile's row is on the map at all. */
	static boolean onMap(int tileY, int zoom)
	{
		return tileY >= 0 && tileY < (1 << zoom);
	}

	/** The address of one tile. */
	static String url(String template, int zoom, int tileX, int tileY)
	{
		return template.replace("{z}", Integer.toString(zoom))
			.replace("{x}", Integer.toString(tileX))
			.replace("{y}", Integer.toString(tileY));
	}

	/** A tile address from the settings file, or OpenStreetMap's when it's missing, not https, or lacks {z}, {x} or {y}. */
	static String cleanUrl(String url)
	{
		if (url == null)
		{
			return DEFAULT_URL;
		}
		String u = url.trim();
		boolean ok = u.toLowerCase(Locale.ROOT).startsWith("https://")
			&& u.contains("{z}") && u.contains("{x}") && u.contains("{y}");
		return ok ? u : DEFAULT_URL;
	}

	/** A latitude and longitude as the window shows them, to four places (about 10 m). */
	static double round(double value)
	{
		return Math.round(value * 10000.0) / 10000.0;
	}
}
