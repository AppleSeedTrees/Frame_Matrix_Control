package com.appleseedtrees.framematrix;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Room light on Windows, from the laptop's ambient light sensor.
 *
 * <p>Java can't reach Windows' sensor API directly, so this starts one small
 * Windows PowerShell process (which comes with Windows) that asks
 * {@code Windows.Devices.Sensors.LightSensor} for a reading every two seconds and
 * prints it. The app reads those lines. Nothing is installed, and the process
 * ends with the app.
 */
final class WindowsLight implements AutoCloseable
{
	private static final Logger log = Logger.getLogger(WindowsLight.class.getName());

	/** Printed when the computer has no light sensor. */
	static final String NONE = "none";
	/** Give up after the reader has stopped this many times. */
	static final int MAX_STARTS = 3;

	static final String SCRIPT = String.join("\n",
		"$ErrorActionPreference = 'SilentlyContinue'",
		"[void][Windows.Devices.Sensors.LightSensor, Windows.Devices.Sensors, ContentType = WindowsRuntime]",
		"$sensor = [Windows.Devices.Sensors.LightSensor]::GetDefault()",
		"while ($true) {",
		"  $reading = $null",
		"  if ($sensor) { $reading = $sensor.GetCurrentReading() }",
		"  if ($reading) { [Console]::WriteLine([string]$reading.IlluminanceInLux) } else { [Console]::WriteLine('" + NONE + "') }",
		"  Start-Sleep -Seconds 2",
		"}");

	private volatile double lux = -1;
	private volatile Process process;
	private volatile boolean closed;

	/** Room light in lux, or -1 with no sensor or no reading yet. */
	double lux()
	{
		return lux;
	}

	/** The PowerShell command that prints readings. */
	static List<String> command()
	{
		String encoded = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
		return List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
			"-EncodedCommand", encoded);
	}

	/** One printed line as lux: -1 for "none" or anything that isn't a number. */
	static double parse(String line)
	{
		if (line == null)
		{
			return -1;
		}
		String s = line.trim();
		if (s.isEmpty() || s.equalsIgnoreCase(NONE))
		{
			return -1;
		}
		try
		{
			double v = Double.parseDouble(s.replace(',', '.'));
			return Double.isFinite(v) && v >= 0 ? v : -1;
		}
		catch (NumberFormatException e)
		{
			return -1;
		}
	}

	void start()
	{
		Thread t = new Thread(this::run, "windows-light");
		t.setDaemon(true);
		t.start();
	}

	private void run()
	{
		for (int starts = 0; starts < MAX_STARTS && !closed; starts++)
		{
			try
			{
				Process p = new ProcessBuilder(command()).redirectErrorStream(true).start();
				process = p;
				p.getOutputStream().close();
				try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8)))
				{
					String line;
					while ((line = in.readLine()) != null && !closed)
					{
						lux = parse(line);
					}
				}
			}
			catch (IOException e)
			{
				log.log(Level.FINE, "Light sensor reader stopped", e);
			}
			lux = -1;
			if (!closed)
			{
				try
				{
					Thread.sleep(30_000);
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
