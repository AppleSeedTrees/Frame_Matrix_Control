package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code --timer}: start, pause or stop the countdown in the app that is already
 * running, through its local API. Handy from a terminal or a keyboard shortcut.
 */
final class TimerCommand
{
	private static final Pattern PART = Pattern.compile("(\\d+)([hms]?)");

	private TimerCommand()
	{
	}

	/**
	 * Parse a length such as {@code 25m}, {@code 90s}, {@code 1h}, {@code 1m30s} or a
	 * bare number of minutes ({@code 25}). Returns seconds.
	 *
	 * @throws IllegalArgumentException if it is not a length, or is outside 1 s to 99 min 59 s
	 */
	static long parseSeconds(String text)
	{
		String s = text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replace(" ", "");
		if (s.isEmpty())
		{
			throw new IllegalArgumentException("no timer length given");
		}
		Matcher m = PART.matcher(s);
		long total = 0;
		int at = 0;
		boolean bare = false;
		while (at < s.length() && m.find(at) && m.start() == at)
		{
			long n = Long.parseLong(m.group(1).length() > 6 ? "9999999" : m.group(1));
			switch (m.group(2))
			{
				case "h":
					total += n * 3600;
					break;
				case "s":
					total += n;
					break;
				case "m":
					total += n * 60;
					break;
				default:
					// A bare number means minutes, and only on its own.
					if (at != 0 || m.end() != s.length())
					{
						throw new IllegalArgumentException("not a timer length: " + text);
					}
					bare = true;
					total += n * 60;
					break;
			}
			at = m.end();
		}
		if (at != s.length() || (bare && total == 0))
		{
			throw new IllegalArgumentException("not a timer length: " + text);
		}
		if (total < 1 || total > CountdownTimer.MAX_SECONDS)
		{
			throw new IllegalArgumentException("the timer can run from 1 second to 99 minutes 59 seconds");
		}
		return total;
	}

	/** Run {@code --timer ARG}. Returns the process exit code. */
	static int run(String arg, int port)
	{
		String a = arg == null ? "" : arg.trim().toLowerCase(Locale.ROOT);
		String path;
		String body = "";
		switch (a)
		{
			case "stop":
			case "cancel":
				path = "/timer/cancel";
				break;
			case "pause":
			case "resume":
				path = "/timer/pause";
				break;
			default:
				try
				{
					body = Long.toString(parseSeconds(a));
				}
				catch (IllegalArgumentException e)
				{
					System.err.println("Frame Matrix Control: " + e.getMessage()
						+ ". Use a length such as 25m, 90s or 1m30s, or stop or pause.");
					return 2;
				}
				path = "/timer";
		}
		int code = post(port, path, body);
		if (code == 204)
		{
			if (path.equals("/timer"))
			{
				System.out.println("Timer started: " + CountdownTimer.clockText(Long.parseLong(body) * 1000));
			}
			return 0;
		}
		if (code < 0)
		{
			System.err.println("Frame Matrix Control is not running on port " + port + ". Start the app first.");
		}
		else
		{
			System.err.println("Frame Matrix Control answered " + code + ". Is it version 0.7.0 or newer?");
		}
		return 1;
	}

	/** POST to the running app. Returns the HTTP status, or -1 if nothing answered. */
	static int post(int port, String path, String body)
	{
		try
		{
			HttpURLConnection c = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path).toURL().openConnection();
			c.setRequestMethod("POST");
			c.setDoOutput(true);
			c.setConnectTimeout(1000);
			c.setReadTimeout(2000);
			c.setRequestProperty("Content-Type", "application/octet-stream");
			try (OutputStream out = c.getOutputStream())
			{
				out.write(body.getBytes(StandardCharsets.US_ASCII));
			}
			return c.getResponseCode();
		}
		catch (IOException e)
		{
			return -1;
		}
	}
}
