package com.appleseedtrees.framematrix;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Local HTTP endpoint the plugin talks to. Binds to the loopback address only,
 * so nothing outside this computer can reach it.
 *
 * <ul>
 *   <li>{@code POST /frame} body: a {@link Frame} ({@value Frame#SIZE} bytes),
 *   Content-Type {@code application/octet-stream}.</li>
 *   <li>{@code POST /clear}: put the modules to sleep.</li>
 *   <li>{@code GET /status}: JSON list of connected modules.</li>
 *   <li>{@code POST /app/show}: bring the running app's window to the front. A second
 *   copy of the app sends this, then exits.</li>
 *   <li>{@code POST /timer} body: the countdown length in seconds as ASCII digits,
 *   such as {@code 1500}. Starts (or restarts) the timer.</li>
 *   <li>{@code POST /timer/pause}: pause the timer, or resume it if paused.</li>
 *   <li>{@code POST /timer/cancel}: stop the timer, or dismiss its ending.</li>
 * </ul>
 *
 * Requiring {@code application/octet-stream} on POSTs means a web page in a
 * browser cannot send frames without a CORS preflight, which this server never
 * approves.
 */
public final class FrameServer implements AutoCloseable
{
	public static final int DEFAULT_PORT = 18765;
	static final String VERSION = "0.8.0";

	private final HttpServer server;
	private final DisplayManager displays;
	private final FrameSink sink;
	private final Runnable onShow;
	private final CountdownTimer timer;

	/**
	 * @param sink   where frames from apps go
	 * @param onShow runs when another copy of the app asks to show the window; may be null
	 */
	public FrameServer(int port, DisplayManager displays, FrameSink sink, Runnable onShow) throws IOException
	{
		this(port, displays, sink, onShow, null);
	}

	/**
	 * @param timer the countdown timer the {@code /timer} requests control; may be null
	 */
	public FrameServer(int port, DisplayManager displays, FrameSink sink, Runnable onShow, CountdownTimer timer)
		throws IOException
	{
		this.displays = displays;
		this.sink = sink;
		this.onShow = onShow;
		this.timer = timer;
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 8);
		server.createContext("/frame", this::frame);
		server.createContext("/clear", this::clear);
		server.createContext("/status", this::status);
		server.createContext("/app/show", this::show);
		server.createContext("/timer", this::timerStart);
		server.createContext("/timer/pause", this::timerPause);
		server.createContext("/timer/cancel", this::timerCancel);
		server.setExecutor(Executors.newSingleThreadExecutor(r ->
		{
			Thread t = new Thread(r, "led-matrix-http");
			t.setDaemon(true);
			return t;
		}));
	}

	public void start()
	{
		server.start();
	}

	public int port()
	{
		return server.getAddress().getPort();
	}

	private void frame(HttpExchange ex) throws IOException
	{
		if (!checkPost(ex))
		{
			return;
		}
		byte[] body = readBody(ex, Frame.SIZE + 1);
		Frame frame;
		try
		{
			frame = Frame.parse(body);
		}
		catch (IllegalArgumentException e)
		{
			reply(ex, 400, e.getMessage());
			return;
		}
		sink.submit(frame);
		reply(ex, 204, null);
	}

	private void clear(HttpExchange ex) throws IOException
	{
		if (!checkPost(ex))
		{
			return;
		}
		readBody(ex, 1024);
		sink.clear();
		reply(ex, 204, null);
	}

	private void show(HttpExchange ex) throws IOException
	{
		if (!checkPost(ex))
		{
			return;
		}
		readBody(ex, 1024);
		if (onShow != null)
		{
			onShow.run();
		}
		reply(ex, 204, null);
	}

	private void timerStart(HttpExchange ex) throws IOException
	{
		if (!"/timer".equals(ex.getRequestURI().getPath()))
		{
			reply(ex, 404, "Not found");
			return;
		}
		if (!checkPost(ex) || !checkTimer(ex))
		{
			return;
		}
		String body = new String(readBody(ex, 16), StandardCharsets.US_ASCII).trim();
		long seconds;
		try
		{
			seconds = Long.parseLong(body);
			timer.start(seconds);
		}
		catch (IllegalArgumentException e)
		{
			reply(ex, 400, "Body must be the timer length in seconds, 1 to " + CountdownTimer.MAX_SECONDS);
			return;
		}
		reply(ex, 204, null);
	}

	private void timerPause(HttpExchange ex) throws IOException
	{
		if (!checkPost(ex) || !checkTimer(ex))
		{
			return;
		}
		readBody(ex, 1024);
		timer.togglePause();
		reply(ex, 204, null);
	}

	private void timerCancel(HttpExchange ex) throws IOException
	{
		if (!checkPost(ex) || !checkTimer(ex))
		{
			return;
		}
		readBody(ex, 1024);
		timer.cancel();
		reply(ex, 204, null);
	}

	private boolean checkTimer(HttpExchange ex) throws IOException
	{
		if (timer == null)
		{
			reply(ex, 404, "No timer");
			return false;
		}
		return true;
	}

	private void status(HttpExchange ex) throws IOException
	{
		if (!"GET".equals(ex.getRequestMethod()))
		{
			reply(ex, 405, "GET only");
			return;
		}
		List<String[]> mods = displays.status();
		StringBuilder sb = new StringBuilder();
		sb.append("{\"version\":\"").append(VERSION).append("\",\"sleeping\":").append(displays.isSleeping())
			.append(",\"modules\":[");
		for (int i = 0; i < mods.size(); i++)
		{
			String[] m = mods.get(i);
			if (i > 0)
			{
				sb.append(',');
			}
			sb.append("{\"side\":\"").append(json(m[0])).append("\",\"port\":\"").append(json(m[1]))
				.append("\",\"serial\":\"").append(json(m[2])).append("\"}");
		}
		sb.append(']');
		if (timer != null)
		{
			sb.append(",\"timer\":{\"state\":\"").append(timer.state().name().toLowerCase())
				.append("\",\"remainingMs\":").append(timer.remainingMs()).append('}');
		}
		sb.append('}');
		ex.getResponseHeaders().set("Content-Type", "application/json");
		reply(ex, 200, sb.toString());
	}

	private boolean checkPost(HttpExchange ex) throws IOException
	{
		if (!"POST".equals(ex.getRequestMethod()))
		{
			reply(ex, 405, "POST only");
			return false;
		}
		String type = ex.getRequestHeaders().getFirst("Content-Type");
		if (type == null || !type.startsWith("application/octet-stream"))
		{
			reply(ex, 415, "Content-Type must be application/octet-stream");
			return false;
		}
		return true;
	}

	private static byte[] readBody(HttpExchange ex, int max) throws IOException
	{
		try (InputStream in = ex.getRequestBody())
		{
			byte[] buf = new byte[max];
			int n = 0;
			int r;
			while (n < max && (r = in.read(buf, n, max - n)) > 0)
			{
				n += r;
			}
			byte[] out = new byte[n];
			System.arraycopy(buf, 0, out, 0, n);
			return out;
		}
	}

	private static void reply(HttpExchange ex, int code, String text) throws IOException
	{
		if (text == null)
		{
			ex.sendResponseHeaders(code, -1);
			ex.close();
			return;
		}
		byte[] b = text.getBytes(StandardCharsets.UTF_8);
		ex.sendResponseHeaders(code, b.length);
		try (OutputStream out = ex.getResponseBody())
		{
			out.write(b);
		}
	}

	private static String json(String s)
	{
		return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	@Override
	public void close()
	{
		server.stop(0);
	}
}
