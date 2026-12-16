package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.Test;

/** The Contrast slider, the history kept for the waterfall, and the waterfall itself. */
public class ContrastAndWaterfallTest
{
	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	@Test
	public void contrastZeroIsTheOriginalLook()
	{
		Shading zero = Shading.forContrast(Shading.DEFAULT_PEAK, 0);
		Shading original = Shading.defaults();
		for (int v = 0; v <= 255; v++)
		{
			assertEquals(original.map(v), zero.map(v));
		}
	}

	@Test
	public void contrastDarkensDimPixelsAndKeepsTheBrightest()
	{
		int peak = Shading.DEFAULT_PEAK;
		Shading low = Shading.forContrast(peak, 0);
		Shading high = Shading.forContrast(peak, 100);
		assertEquals(peak, low.map(255));
		assertEquals(peak, high.map(255));
		assertEquals(1, high.map(1));
		// Mid and dim levels end up well below where they were.
		assertTrue(high.map(150) < low.map(150) / 2);
		assertTrue(high.map(60) < low.map(60));
		// Every step of the slider only darkens, never brightens.
		for (int c = 1; c <= 100; c++)
		{
			Shading a = Shading.forContrast(peak, c - 1);
			Shading b = Shading.forContrast(peak, c);
			for (int v = 1; v <= 255; v++)
			{
				assertTrue(b.map(v) <= a.map(v));
				assertTrue(b.map(v) >= 1);
				assertTrue(b.map(v) >= b.map(v - 1));
			}
		}
	}

	@Test
	public void contrastIsSavedAndClamped() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		assertEquals(0, s.contrast());
		s.setContrast(140);
		assertEquals(100, s.contrast());
		s.setContrast(35);
		assertEquals(35, new Settings(file).contrast());
		Files.deleteIfExists(file);
	}

	@Test
	public void displaysUseTheContrastFromTheCompositor()
	{
		Settings settings = new Settings(null);
		DisplayManager dm = new DisplayManager(ArrayList::new, new SideMap(null));
		Compositor c = new Compositor(dm, settings, m -> new Reading(0.5, 50, "50", true),
			new CompositorTest.TestClock());
		settings.setContrast(80);
		c.tick();
		assertEquals(80, c.snapshot().contrast);
		dm.apply(new Frame(new byte[Frame.PIXELS], new byte[Frame.PIXELS], 40, false));
		Shading expected = Shading.forContrast(40, 80);
		for (int v = 0; v <= 255; v++)
		{
			assertEquals(expected.map(v), dm.shading().map(v));
		}
		// The preview uses the same table as the modules.
		assertEquals(Shading.forContrast(c.snapshot().peak, 80).map(120), c.snapshot().shading().map(120));
	}

	@Test
	public void previewDimsWithContrast()
	{
		Shading low = Shading.forContrast(51, 0);
		Shading high = Shading.forContrast(51, 100);
		int lowLook = MatrixPreview.colorFor(low.map(90), 51).getRed();
		int highLook = MatrixPreview.colorFor(high.map(90), 51).getRed();
		assertTrue(highLook < lowLook);
		assertEquals(255, MatrixPreview.colorFor(51, 51).getRed());
	}

	@Test
	public void historyKeepsTheNewestSamples()
	{
		History h = new History();
		assertTrue(Double.isNaN(h.newestFirst(3)[0]));
		for (int i = 0; i < History.SIZE + 5; i++)
		{
			h.add(i);
		}
		assertEquals(History.SIZE, h.count());
		double[] last = h.newestFirst(3);
		assertEquals(History.SIZE + 4, last[0], 0);
		assertEquals(History.SIZE + 3, last[1], 0);
		assertEquals(History.SIZE + 2, last[2], 0);
	}

	@Test
	public void waterfallPutsTheNewestRowAtTheBottomAndFadesUpward()
	{
		double[] older = new double[Frame.HEIGHT - 1];
		java.util.Arrays.fill(older, 1.0);
		byte[] img = WaterfallBar.render(1.0, older, Frame.HEIGHT);
		assertEquals(WaterfallBar.NEWEST, at(img, Frame.WIDTH - 1, Frame.HEIGHT - 1));
		assertEquals(WaterfallBar.OLDEST, at(img, Frame.WIDTH - 1, 0));
		for (int y = 1; y < Frame.HEIGHT; y++)
		{
			assertTrue(at(img, Frame.WIDTH - 1, y) >= at(img, Frame.WIDTH - 1, y - 1));
		}
	}

	@Test
	public void waterfallValueIsHowFarTheLineReaches()
	{
		byte[] img = WaterfallBar.render(0.5, new double[0], 1);
		// 4.5 columns: four of body, a partly lit tip in the fifth, nothing after.
		int body = (int) Math.round(WaterfallBar.NEWEST * WaterfallBar.BODY);
		assertEquals(body, at(img, 0, 0));
		assertEquals(body, at(img, 3, 0));
		assertTrue(at(img, 4, 0) > body);
		assertEquals(0, at(img, 5, 0));
		// No reading: one dim dot in the middle.
		byte[] gap = WaterfallBar.render(-1, new double[0], 1);
		assertEquals(WaterfallBar.GAP, at(gap, Frame.WIDTH / 2, 0));
		assertEquals(0, at(gap, 0, 0));
	}

	@Test
	public void compositorFeedsTheWaterfallOneSampleASecond()
	{
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setStyle(Side.LEFT, Style.WATERFALL);
		settings.setSource(Side.RIGHT, Source.OFF);
		double[] cpu = {0.2};
		SystemStats stats = m -> m == Metric.CPU ? new Reading(cpu[0], 0, "cpu", true) : Reading.unavailable("x");
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings, stats, clock);
		c.tick();
		cpu[0] = 0.9;
		for (int i = 0; i < 10; i++)
		{
			clock.millis += Compositor.TICK_MS;
			c.tick();
		}
		// One second later a second sample is in: the row above the live one holds
		// it (0.9), and the row above that the first one (0.2 of 9 columns, under 2).
		byte[] img = c.snapshot().left;
		assertTrue(at(img, 7, Frame.HEIGHT - 2) > 0);
		int row = Frame.HEIGHT - 3;
		assertTrue(at(img, 0, row) > 0);
		assertEquals(0, at(img, 3, row));
		assertEquals(WaterfallBar.GAP, at(img, Frame.WIDTH / 2, Frame.HEIGHT - 4));
		// The newest row has eased most of the way to 0.9.
		assertTrue(at(img, 6, Frame.HEIGHT - 1) > 0);
	}
}
