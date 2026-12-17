package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.Test;

/** Reading room light on Windows. */
public class WindowsLightTest
{
	@Test
	public void readingsAreParsed()
	{
		assertEquals(312.5, WindowsLight.parse("312.5\r"), 1e-9);
		assertEquals(0, WindowsLight.parse("0"), 1e-9);
		// Some regional settings write a decimal comma.
		assertEquals(41.25, WindowsLight.parse("41,25"), 1e-9);
		assertEquals(-1, WindowsLight.parse("none"), 1e-9);
		assertEquals(-1, WindowsLight.parse(""), 1e-9);
		assertEquals(-1, WindowsLight.parse(null), 1e-9);
		assertEquals(-1, WindowsLight.parse("Exception calling GetDefault"), 1e-9);
		assertEquals(-1, WindowsLight.parse("-3"), 1e-9);
	}

	@Test
	public void commandRunsTheSensorScript()
	{
		List<String> cmd = WindowsLight.command();
		assertEquals("powershell.exe", cmd.get(0));
		assertEquals("-EncodedCommand", cmd.get(cmd.size() - 2));
		String script = new String(Base64.getDecoder().decode(cmd.get(cmd.size() - 1)), StandardCharsets.UTF_16LE);
		assertEquals(WindowsLight.SCRIPT, script);
		assertTrue(script.contains("LightSensor"));
		assertTrue(script.contains("IlluminanceInLux"));
	}

	@Test
	public void noReadingBeforeItStarts()
	{
		assertEquals(-1, new WindowsLight().lux(), 1e-9);
	}
}
