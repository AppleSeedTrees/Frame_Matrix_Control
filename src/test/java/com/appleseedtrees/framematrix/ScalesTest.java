package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

public class ScalesTest
{
	@Test
	public void temperatureRunsFromIdleToOneHundred()
	{
		Scales.Temperature t = new Scales.Temperature();
		assertEquals(0, t.update(45).fraction, 1e-9);
		assertEquals(0.5, t.update(72.5).fraction, 1e-9);
		assertEquals(1, t.update(100).fraction, 1e-9);
		assertEquals(1, t.update(105).fraction, 1e-9);
		assertEquals(99, t.update(105).digits);
		// A cooler idle later lowers the floor.
		assertEquals(0, t.update(40).fraction, 1e-9);
		assertEquals(0.5, t.update(70).fraction, 1e-9);
	}

	@Test
	public void temperatureWithoutASensorIsUnavailable()
	{
		assertFalse(new Scales.Temperature().update(0).available);
		assertFalse(new Scales.Temperature().update(Double.NaN).available);
	}

	@Test
	public void fanScalesToTheFastestSeen()
	{
		Scales.Fan f = new Scales.Fan();
		assertEquals(0.5, f.update(new int[]{2000}).fraction, 1e-9);
		assertEquals(20, f.update(new int[]{2000}).digits);
		f.update(new int[]{5000, 100});
		assertEquals(0.5, f.update(new int[]{2500}).fraction, 1e-9);
		assertTrue(f.update(new int[]{0}).available);
		assertFalse(new Scales.Fan().update(new int[0]).available);
	}

	@Test
	public void networkScaleFollowsTheBusiestMinute()
	{
		Scales.Network n = new Scales.Network();
		Reading quiet = n.update(0, 50_000);
		assertEquals(0.5, quiet.fraction, 1e-9);
		// A 3 Mbit/s burst moves the scale to 5 Mbit/s.
		assertEquals(0.6, n.update(1_000, 3_000_000).fraction, 1e-9);
		assertEquals(0.01, n.update(2_000, 50_000).fraction, 1e-9);
		// A minute later the burst has aged out and the scale drops back.
		assertEquals(0.5, n.update(62_500, 50_000).fraction, 1e-9);
		assertEquals(10_000_000_000L, Scales.Network.scaleFor(1e12));
		assertEquals("3 Mbit/s", Scales.Network.rate(3_000_000));
		assertEquals("1.5 Mbit/s", Scales.Network.rate(1_500_000));
	}

	@Test
	public void stylesAreSavedPerSideWithOldDefaults() throws IOException
	{
		Path dir = Files.createTempDirectory("fmc");
		Path file = dir.resolve("settings.properties");
		Files.write(file, "left.source=cpu\nright.source=memory\n".getBytes());
		Settings old = new Settings(file);
		assertEquals(Style.FLAMES, old.style(Side.LEFT));
		assertEquals(Style.DASHBOARD, old.style(Side.RIGHT));
		old.setStyle(Side.RIGHT, Style.FLAMES);
		assertEquals(Style.FLAMES, new Settings(file).style(Side.RIGHT));
	}
}
