package com.appleseedtrees.framematrix;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * A small slippy map for picking where you are: it shows a pin at the chosen
 * place, a click moves the pin there, dragging moves the map and the mouse
 * wheel (or + and -) zooms. The OpenStreetMap credit sits in the bottom-right
 * corner, as their policy asks, and opens their copyright page.
 */
final class MapPicker extends JComponent
{
	/** Where the map's pictures come from. */
	interface TileSource extends AutoCloseable
	{
		/** The tile if it's ready; otherwise null, and it's fetched if it's still in view when its turn comes. */
		BufferedImage tile(int zoom, int x, int y);

		/** The tiles in view now ("zoom/x/y"), so ones panned away from aren't fetched. */
		void want(Set<String> keys);

		/** Called when a tile arrives, and with a line of status (empty when fine). */
		void listen(Runnable loaded, Consumer<String> status);

		@Override
		void close();
	}

	static final String ATTRIBUTION = "\u00A9 OpenStreetMap contributors";
	static final String COPYRIGHT_URL = "https://www.openstreetmap.org/copyright";
	/** How far the mouse may move between press and release and still count as a click. */
	private static final int CLICK_SLOP = 4;

	private final TileSource source;
	private int zoom = 3;
	/** The map's middle, in world pixels at {@link #zoom}. */
	private double centerX = MapTiles.x(0, 3);
	private double centerY = MapTiles.y(30, 3);
	private double markerLat = Double.NaN;
	private double markerLon = Double.NaN;
	private Consumer<double[]> onPick = p -> {};
	private volatile String status = "";
	private Rectangle creditBox = new Rectangle();

	MapPicker(TileSource source)
	{
		this.source = source;
		setPreferredSize(new Dimension(440, 220));
		setFocusable(true);
		setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
		setToolTipText("Click to move your location there. Drag to move the map; scroll or press + and - to zoom.");
		source.listen(() -> SwingUtilities.invokeLater(this::repaint), s ->
		{
			status = s == null ? "" : s;
			SwingUtilities.invokeLater(this::repaint);
		});
		Mouse mouse = new Mouse();
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		addMouseWheelListener(mouse);
		addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				int step = 64;
				switch (e.getKeyCode())
				{
					case KeyEvent.VK_LEFT -> pan(-step, 0);
					case KeyEvent.VK_RIGHT -> pan(step, 0);
					case KeyEvent.VK_UP -> pan(0, -step);
					case KeyEvent.VK_DOWN -> pan(0, step);
					case KeyEvent.VK_PLUS, KeyEvent.VK_EQUALS, KeyEvent.VK_ADD -> zoomBy(1);
					case KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT -> zoomBy(-1);
					case KeyEvent.VK_ENTER, KeyEvent.VK_SPACE -> pickAt(getWidth() / 2, getHeight() / 2);
					default -> { }
				}
			}
		});
	}

	/** Called with {latitude, longitude} when a click moves the pin. */
	void onPick(Consumer<double[]> listener)
	{
		onPick = listener == null ? p -> {} : listener;
	}

	int zoom()
	{
		return zoom;
	}

	double markerLat()
	{
		return markerLat;
	}

	double markerLon()
	{
		return markerLon;
	}

	/** Put the pin at a place (NaN hides it) and, if {@code recenter}, move the map to it. */
	void setMarker(double lat, double lon, boolean recenter)
	{
		boolean ok = Double.isFinite(lat) && Double.isFinite(lon);
		markerLat = ok ? lat : Double.NaN;
		markerLon = ok ? lon : Double.NaN;
		if (ok && recenter)
		{
			centerOn(lat, lon, Math.max(zoom, 10));
		}
		repaint();
	}

	/** Show a place in the middle at a zoom level. */
	void centerOn(double lat, double lon, int level)
	{
		zoom = MapTiles.clampZoom(level);
		centerX = MapTiles.x(lon, zoom);
		centerY = MapTiles.y(lat, zoom);
		clampCenter();
		repaint();
	}

	/** The latitude and longitude under a point of the component. */
	double[] latLonAt(int px, int py)
	{
		double wx = centerX + px - getWidth() / 2.0;
		double wy = centerY + py - getHeight() / 2.0;
		return new double[] {MapTiles.lat(wy, zoom), MapTiles.lon(wx, zoom)};
	}

	/** Zoom in (+1) or out (-1), keeping the middle where it is. */
	void zoomBy(int steps)
	{
		zoomAround(steps, getWidth() / 2, getHeight() / 2);
	}

	/** Zoom keeping the spot under ({@code px}, {@code py}) under it. */
	void zoomAround(int steps, int px, int py)
	{
		int next = MapTiles.clampZoom(zoom + steps);
		if (next == zoom)
		{
			return;
		}
		double dx = px - getWidth() / 2.0;
		double dy = py - getHeight() / 2.0;
		double scale = Math.pow(2, next - zoom);
		centerX = (centerX + dx) * scale - dx;
		centerY = (centerY + dy) * scale - dy;
		zoom = next;
		clampCenter();
		repaint();
	}

	void pan(double dx, double dy)
	{
		centerX += dx;
		centerY += dy;
		clampCenter();
		repaint();
	}

	/** Move the pin to a point of the component and say so. */
	void pickAt(int px, int py)
	{
		double[] ll = latLonAt(px, py);
		double lat = MapTiles.round(ll[0]);
		double lon = MapTiles.round(ll[1]);
		markerLat = lat;
		markerLon = lon;
		repaint();
		onPick.accept(new double[] {lat, lon});
	}

	private void clampCenter()
	{
		double size = MapTiles.worldSize(zoom);
		// East and west wrap round; north and south stop at the map's edge.
		centerX = ((centerX % size) + size) % size;
		double half = getHeight() / 2.0;
		if (size <= getHeight())
		{
			centerY = size / 2;
		}
		else
		{
			centerY = Math.max(half, Math.min(size - half, centerY));
		}
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			g.setColor(new Color(0xAAD3DF));
			g.fillRect(0, 0, w, h);
			double left = centerX - w / 2.0;
			double top = centerY - h / 2.0;
			int t = MapTiles.TILE;
			int x0 = (int) Math.floor(left / t);
			int x1 = (int) Math.floor((left + w - 1) / t);
			int y0 = (int) Math.floor(top / t);
			int y1 = (int) Math.floor((top + h - 1) / t);
			Set<String> inView = new HashSet<>();
			for (int ty = y0; ty <= y1; ty++)
			{
				for (int tx = x0; tx <= x1; tx++)
				{
					if (MapTiles.onMap(ty, zoom))
					{
						inView.add(TileStore.key(zoom, MapTiles.wrap(tx, zoom), ty));
					}
				}
			}
			source.want(inView);
			for (int ty = y0; ty <= y1; ty++)
			{
				if (!MapTiles.onMap(ty, zoom))
				{
					continue;
				}
				for (int tx = x0; tx <= x1; tx++)
				{
					int sx = (int) Math.round(tx * (double) t - left);
					int sy = (int) Math.round(ty * (double) t - top);
					BufferedImage img = source.tile(zoom, MapTiles.wrap(tx, zoom), ty);
					if (img != null)
					{
						g.drawImage(img, sx, sy, t, t, null);
					}
					else
					{
						g.setColor(new Color(0xE8E4DC));
						g.fillRect(sx, sy, t, t);
						g.setColor(new Color(0xD6D1C7));
						g.drawRect(sx, sy, t - 1, t - 1);
					}
				}
			}
			drawMarker(g, left, top);
			drawCredit(g, w, h);
			String s = status;
			if (!s.isEmpty())
			{
				label(g, s, 6, 6, false);
			}
			if (isFocusOwner())
			{
				g.setColor(new Color(0x3B82F6));
				g.setStroke(new BasicStroke(2f));
				g.drawRect(1, 1, w - 3, h - 3);
			}
		}
		finally
		{
			g.dispose();
		}
	}

	/** Where the pin falls on screen, taking the copy of the world nearest the middle; null when there's no pin. */
	Point markerPoint()
	{
		if (!Double.isFinite(markerLat))
		{
			return null;
		}
		double size = MapTiles.worldSize(zoom);
		double mx = MapTiles.x(markerLon, zoom);
		double dx = mx - centerX;
		dx -= Math.round(dx / size) * size;
		double my = MapTiles.y(markerLat, zoom);
		return new Point((int) Math.round(getWidth() / 2.0 + dx), (int) Math.round(getHeight() / 2.0 + my - centerY));
	}

	private void drawMarker(Graphics2D g, double left, double top)
	{
		Point p = markerPoint();
		if (p == null)
		{
			return;
		}
		// A pin whose tip is the place.
		Path2D pin = new Path2D.Double();
		pin.moveTo(p.x, p.y);
		pin.curveTo(p.x - 4, p.y - 8, p.x - 10, p.y - 12, p.x - 10, p.y - 19);
		pin.curveTo(p.x - 10, p.y - 25, p.x - 5, p.y - 29, p.x, p.y - 29);
		pin.curveTo(p.x + 5, p.y - 29, p.x + 10, p.y - 25, p.x + 10, p.y - 19);
		pin.curveTo(p.x + 10, p.y - 12, p.x + 4, p.y - 8, p.x, p.y);
		pin.closePath();
		g.setColor(new Color(0, 0, 0, 60));
		g.fillOval(p.x - 6, p.y - 2, 12, 4);
		g.setColor(new Color(0xE0443E));
		g.fill(pin);
		g.setColor(new Color(0x8E1F1B));
		g.setStroke(new BasicStroke(1.2f));
		g.draw(pin);
		g.setColor(Color.WHITE);
		g.fillOval(p.x - 4, p.y - 23, 8, 8);
	}

	private void drawCredit(Graphics2D g, int w, int h)
	{
		creditBox = label(g, ATTRIBUTION, w, h, true);
	}

	/** A small text box; {@code corner} puts it in the bottom-right, ending at (x, y). */
	private Rectangle label(Graphics2D g, String text, int x, int y, boolean corner)
	{
		Font f = getFont() == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 11) : getFont().deriveFont(11f);
		g.setFont(f);
		FontMetrics fm = g.getFontMetrics();
		int bw = fm.stringWidth(text) + 8;
		int bh = fm.getHeight() + 2;
		int bx = corner ? x - bw : x;
		int by = corner ? y - bh : y;
		g.setColor(new Color(255, 255, 255, 215));
		g.fillRect(bx, by, bw, bh);
		g.setColor(corner ? new Color(0x1F4E9A) : new Color(0x333333));
		g.drawString(text, bx + 4, by + 1 + fm.getAscent());
		return new Rectangle(bx, by, bw, bh);
	}

	/** Whether a point is on the OpenStreetMap credit, which opens their copyright page. */
	boolean onCredit(int px, int py)
	{
		return creditBox.contains(px, py);
	}

	private static void open(String url)
	{
		try
		{
			if (java.awt.Desktop.isDesktopSupported())
			{
				java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
			}
		}
		catch (Exception ignored)
		{
			// No browser: the credit still shows.
		}
	}

	private final class Mouse extends MouseAdapter
	{
		private Point press;
		private Point last;
		private boolean dragged;
		/** Touchpads scroll in small steps; zoom once they add up to a whole notch. */
		private double wheel;

		@Override
		public void mousePressed(MouseEvent e)
		{
			requestFocusInWindow();
			press = e.getPoint();
			last = e.getPoint();
			dragged = false;
		}

		@Override
		public void mouseDragged(MouseEvent e)
		{
			if (last == null)
			{
				return;
			}
			if (press.distance(e.getPoint()) > CLICK_SLOP)
			{
				dragged = true;
				setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
			}
			pan(last.x - e.getX(), last.y - e.getY());
			last = e.getPoint();
		}

		@Override
		public void mouseReleased(MouseEvent e)
		{
			setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
			if (press != null && !dragged && SwingUtilities.isLeftMouseButton(e))
			{
				if (onCredit(e.getX(), e.getY()))
				{
					open(COPYRIGHT_URL);
				}
				else
				{
					pickAt(e.getX(), e.getY());
				}
			}
			press = null;
			last = null;
		}

		@Override
		public void mouseMoved(MouseEvent e)
		{
			setCursor(Cursor.getPredefinedCursor(onCredit(e.getX(), e.getY()) ? Cursor.HAND_CURSOR : Cursor.CROSSHAIR_CURSOR));
		}

		@Override
		public void mouseWheelMoved(MouseWheelEvent e)
		{
			wheel += e.getPreciseWheelRotation();
			if (Math.abs(wheel) >= 1)
			{
				zoomAround(wheel < 0 ? 1 : -1, e.getX(), e.getY());
				wheel = 0;
			}
		}
	}
}
