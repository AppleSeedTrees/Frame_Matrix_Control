package com.appleseedtrees.framematrix;

import java.util.List;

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
	/** Printed when the computer has no light sensor. */
	static final String NONE = "none";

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
	private final PowerShellReader reader = new PowerShellReader("windows-light", SCRIPT,
		line -> lux = parse(line), () -> lux = -1);

	/** Room light in lux, or -1 with no sensor or no reading yet. */
	double lux()
	{
		return lux;
	}

	/** The PowerShell command that prints readings. */
	static List<String> command()
	{
		return PowerShellReader.command(SCRIPT);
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
		reader.start();
	}

	@Override
	public void close()
	{
		reader.close();
	}
}
