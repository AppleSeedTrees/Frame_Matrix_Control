package com.appleseedtrees.framematrix;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs one small Windows PowerShell script (PowerShell comes with Windows) that
 * prints a reading per line, and hands each line to the app. Used for what Java
 * can't read on Windows by itself, such as the light sensor and GPU load. If the
 * script stops, it is started again a few times; it ends with the app.
 */
final class PowerShellReader implements AutoCloseable
{
	private static final Logger log = Logger.getLogger(PowerShellReader.class.getName());

	/** Give up after the script has stopped this many times. */
	static final int MAX_STARTS = 3;
	/** Wait this long before starting it again. */
	static final long RESTART_MS = 30_000;

	private final String name;
	private final String script;
	private final Consumer<String> onLine;
	private final Runnable onStop;
	private volatile Process process;
	private volatile boolean closed;

	/**
	 * @param onLine gets each printed line
	 * @param onStop runs each time the script stops, to clear the last reading
	 */
	PowerShellReader(String name, String script, Consumer<String> onLine, Runnable onStop)
	{
		this.name = name;
		this.script = script;
		this.onLine = onLine;
		this.onStop = onStop;
	}

	/** The PowerShell command that runs a script, passed encoded so no quoting can break it. */
	static List<String> command(String script)
	{
		String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
		return List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
			"-EncodedCommand", encoded);
	}

	void start()
	{
		Thread t = new Thread(this::run, name);
		t.setDaemon(true);
		t.start();
	}

	private void run()
	{
		for (int starts = 0; starts < MAX_STARTS && !closed; starts++)
		{
			try
			{
				Process p = new ProcessBuilder(command(script)).redirectErrorStream(true).start();
				process = p;
				p.getOutputStream().close();
				try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8)))
				{
					String line;
					while ((line = in.readLine()) != null && !closed)
					{
						onLine.accept(line);
					}
				}
			}
			catch (IOException | RuntimeException e)
			{
				log.log(Level.FINE, name + " stopped", e);
			}
			onStop.run();
			if (!closed)
			{
				try
				{
					Thread.sleep(RESTART_MS);
				}
				catch (InterruptedException e)
				{
					return;
				}
			}
		}
	}

	@Override
	public void close()
	{
		closed = true;
		Process p = process;
		if (p != null)
		{
			p.destroy();
		}
	}
}
