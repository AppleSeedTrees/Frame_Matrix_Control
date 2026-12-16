package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Icons, the peak line, the fractional flame top, the core heatmap and the mirrored bars. */
public class NewStylesTest
{
	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	private static int rowSum(byte[] img, int y)
	{
		int sum = 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			sum += at(img, x, y);
		}
		return sum;
	}

	private static int litSum(byte[] img)
	{
		int sum = 0;
		for (byte b : img)
		{
			sum += b & 0xFF;
		}
		return sum;
	}

	// ---- icons ---------------------------------------------------------------

	@Test
	public void everyReadingHasAnIconThatFitsTheTopRows()
	{
		for (Metric m : Metric.values())
		{
			String[] icon = BarLabel.icon(m);
			assertEquals(m.name(), BarLabel.ICON_ROWS, icon.length);
			for (String row : icon)
			{
				assertEquals(m.name(), icon[0].length(), row.length());
				assertTrue(m.name(), row.length() <= Frame.WIDTH);
				assertTrue(m.name(), row.matches("[01]+"));
			}
			byte[] img = new byte[Frame.PIXELS];
			BarLabel.drawIcon(img, m);
			assertTrue(m.name(), litSum(img) > 0);
			for (int y = BarLabel.ICON_ROWS; y < Frame.HEIGHT; y++)
			{
				assertEquals(m.name(), 0, rowSum(img, y));
			}
		}
	}

	@Test
	public void cpuAndTemperatureIconsDiffer()
	{
		assertFalse(Arrays.equals(BarLabel.icon(Metric.CPU), BarLabel.icon(Metric.TEMPERATURE)));
		assertFalse(Arrays.equals(BarLabel.icon(Metric.TEMPERATURE), BarLabel.icon(Metric.GPU_TEMP)));
	}

	@Test
	public void theBarMovesDownUnderTheIconWithABlankRowBetween()
	{
		byte[] bar = FlameBar.render(1.0, 2.0, BarLabel.BAR_ROWS);
		byte[] img = BarLabel.belowIcon(bar);
		for (int y = 0; y < BarLabel.BAR_TOP; y++)
		{
			assertEquals(0, rowSum(img, y));
		}
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < BarLabel.BAR_ROWS; y++)
			{
				assertEquals(at(bar, x, y), at(img, x, y + BarLabel.BAR_TOP));
			}
		}
	}

	// ---- peak line -------------------------------------------------------------

	@Test
	public void peakIsTheHighestRecentValueIgnoringGaps()
	{
		assertEquals(0.8, BarLabel.peak(0.3, new double[]{0.5, Double.NaN, 0.8, 0.2}), 1e-9);
		assertEquals(0.3, BarLabel.peak(0.3, new double[]{Double.NaN, 0.1}), 1e-9);
		assertTrue(BarLabel.showPeak(0.3, 0.8));
		assertFalse(BarLabel.showPeak(0.5, 0.52));
	}

	@Test
	public void peakLineOnlyFillsDarkPixels()
	{
		byte[] img = new byte[Frame.PIXELS];
		img[Frame.index(3, 10)] = (byte) 200;
		BarLabel.peakRow(img, 10);
		assertEquals(200, at(img, 3, 10));
		assertEquals(BarLabel.PEAK_LEVEL, at(img, 0, 10));
		assertEquals(0, rowSum(img, 9));
		BarLabel.peakRow(img, -1);
		BarLabel.peakRow(img, Frame.HEIGHT);
	}

	@Test
	public void dashboardPeakLightsTheSegmentDimly()
	{
		byte[] img = DashMeter.render(0.2, 20, 0);
		int before = litSum(img);
		DashMeter.markPeak(img, 0.8, Frame.HEIGHT);
		assertTrue(litSum(img) > before);
		// Segment 8 (0-based) of 11 holds 0.8; its row is lit at the peak level, the one above is not.
		int y = Frame.HEIGHT - 1 - 2 * 8;
		assertEquals(DashMeter.PEAK, at(img, Frame.WIDTH - 1, y));
		assertTrue(at(img, Frame.WIDTH - 1, y - 2) < DashMeter.PEAK);
	}

	@Test
	public void compositorDrawsIconAndPeakLineWhenTurnedOn()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		double[] cpu = {0.9};
		SystemStats stats = m -> m == Metric.CPU ? new Reading(cpu[0], (int) (cpu[0] * 100), "cpu", true)
			: Reading.unavailable("none");
		Compositor c = new Compositor(displays, settings, stats, clock);
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setStyle(Side.LEFT, Style.RAIN);
		settings.setIcon(Side.LEFT, true);
		settings.setPeakLine(Side.LEFT, true);
		c.tick();
		// The load drops; the peak line stays where the 0.9 was.
		cpu[0] = 0.1;
		for (int i = 0; i < 40; i++)
		{
			clock.millis += Compositor.TICK_MS;
			c.tick();
		}
		byte[] img = c.snapshot().left;
		byte[] icon = new byte[Frame.PIXELS];
		BarLabel.drawIcon(icon, Metric.CPU);
		for (int y = 0; y < BarLabel.ICON_ROWS; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertEquals(at(icon, x, y), at(img, x, y));
			}
		}
		int peakRow = BarLabel.BAR_TOP + (int) Math.round(RainBar.level(0.9, BarLabel.BAR_ROWS));
		int dimLine = 0;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			if (at(img, x, peakRow) == BarLabel.PEAK_LEVEL)
			{
				dimLine++;
			}
		}
		assertTrue("peak line pixels: " + dimLine, dimLine >= Frame.WIDTH - 2);

		// Off again: the plain full-height rain, with nothing in the icon rows.
		settings.setIcon(Side.LEFT, false);
		settings.setPeakLine(Side.LEFT, false);
		clock.millis += Compositor.TICK_MS;
		c.tick();
		for (int y = 0; y < BarLabel.ICON_ROWS - 1; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertTrue(at(c.snapshot().left, x, y) != BarLabel.ICON_LEVEL);
			}
		}
	}

	@Test
	public void iconAndPeakSettingsAreSaved() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		s.setIcon(Side.RIGHT, true);
		s.setPeakLine(Side.LEFT, true);
		Settings again = new Settings(file);
		assertTrue(again.icon(Side.RIGHT));
		assertFalse(again.icon(Side.LEFT));
		assertTrue(again.peakLine(Side.LEFT));
		assertFalse(again.peakLine(Side.RIGHT));
	}

	// ---- fractional flame top -------------------------------------------------------

	@Test
	public void flameBarGlidesBetweenRows()
	{
		// A small rise lights a little more of the module, without waiting for a whole row.
		double t = 1.0;
		int a = litSum(FlameBar.render(0.500, t));
		int b = litSum(FlameBar.render(0.510, t));
		int c = litSum(FlameBar.render(0.520, t));
		assertTrue(a + " " + b, b > a);
		assertTrue(b + " " + c, c > b);
	}

	@Test
	public void flameTopMatchesTheOldHeadroom()
	{
		assertEquals(FlameBar.HEADROOM, FlameBar.top(1, Frame.HEIGHT), 1e-9);
		assertEquals(Frame.HEIGHT, FlameBar.top(0, Frame.HEIGHT), 1e-9);
	}

	// ---- core heatmap ------------------------------------------------------------

	@Test
	public void sixteenThreadsBecomeEightColumns()
	{
		assertEquals(1, CoreHeatmap.groupSize(8));
		assertEquals(8, CoreHeatmap.columns(8));
		assertEquals(2, CoreHeatmap.groupSize(16));
		assertEquals(8, CoreHeatmap.columns(16));
		assertEquals(3, CoreHeatmap.groupSize(24));
		assertEquals(8, CoreHeatmap.columns(24));
		assertEquals(9, CoreHeatmap.columns(9));
	}

	@Test
	public void heatmapPutsTheNewestRowAtTheBottomAndAveragesThreadPairs()
	{
		double[] newest = new double[16];
		newest[4] = 1.0;
		newest[5] = 0.5;
		double[] older = new double[16];
		older[0] = 1.0;
		older[1] = 1.0;
		List<double[]> rows = new ArrayList<>();
		rows.add(newest);
		rows.add(older);
		byte[] img = CoreHeatmap.render(rows);
		int bottom = Frame.HEIGHT - 1;
		assertEquals(CoreHeatmap.level(0.75), at(img, 2, bottom));
		assertEquals(0, at(img, 0, bottom));
		assertEquals(255, at(img, 0, bottom - 1));
		assertEquals(0, at(img, 2, bottom - 1));
		assertEquals(0, rowSum(img, bottom - 2));
		// Eight columns from the left; the ninth stays dark.
		assertEquals(0, at(img, 8, bottom));
	}

	@Test
	public void heatmapLevels()
	{
		assertEquals(0, CoreHeatmap.level(0.01));
		assertEquals(CoreHeatmap.MIN_LEVEL, CoreHeatmap.level(0.04));
		assertEquals(255, CoreHeatmap.level(1));
		assertEquals(128, CoreHeatmap.level(0.5));
	}

	@Test
	public void heatmapWithoutReadingsShowsDashes()
	{
		byte[] img = CoreHeatmap.render(new ArrayList<>());
		assertTrue(litSum(img) > 0);
		assertTrue(litSum(img) < 20 * CoreHeatmap.NO_DATA_LEVEL);
	}

	@Test
	public void compositorFeedsTheHeatmapTwiceASecond()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		Compositor c = new Compositor(displays, settings, m -> Reading.unavailable("none"), clock);
		double[] loads = new double[8];
		c.setCores(() -> loads.clone());
		settings.setSource(Side.RIGHT, Source.CORES);
		loads[3] = 1.0;
		c.tick();
		loads[3] = 0;
		loads[6] = 1.0;
		clock.millis += Compositor.CORE_SAMPLE_MS;
		c.tick();
		byte[] img = c.snapshot().right;
		int bottom = Frame.HEIGHT - 1;
		assertEquals(255, at(img, 6, bottom));
		assertEquals(255, at(img, 3, bottom - 1));
		assertTrue(c.coresText(), c.coresText().startsWith("8 threads in 8 columns"));
	}

	// ---- mirrored bars -------------------------------------------------------------

	@Test
	public void mirrorBarsGrowAwayFromTheMiddle()
	{
		byte[] img = MirrorBars.render(1.0, 0);
		// Top bar: full, from the middle up to just under the arrow.
		for (int k = 0; k < MirrorBars.BAR_ROWS; k++)
		{
			assertTrue(rowSum(img, MirrorBars.TOP_START - k) > 0);
		}
		assertEquals(MirrorBars.TIP, at(img, 4, MirrorBars.TOP_START - MirrorBars.BAR_ROWS + 1));
		// Bottom bar: empty, and the two middle rows stay dark between the bars.
		for (int k = 0; k < MirrorBars.BAR_ROWS; k++)
		{
			assertEquals(0, rowSum(img, MirrorBars.BOTTOM_START + k));
		}
		assertEquals(0, at(img, 4, MirrorBars.TOP_START + 1));
		assertEquals(0, at(img, 4, MirrorBars.BOTTOM_START - 1));
		// Arrows at both ends.
		assertTrue(rowSum(img, 0) > 0);
		assertTrue(rowSum(img, Frame.HEIGHT - 1) > 0);
	}

	@Test
	public void mirrorBarTipCarriesTheFraction()
	{
		// 0.5 of 13 rows is 6.5: six whole rows, then a half-lit tip row.
		byte[] img = MirrorBars.render(0, 0.5);
		int tipRow = MirrorBars.BOTTOM_START + 6;
		assertEquals((int) Math.round(MirrorBars.TIP * 0.5), at(img, 4, tipRow));
		assertEquals(0, rowSum(img, tipRow + 1));
		byte[] more = MirrorBars.render(0, 0.52);
		assertTrue(at(more, 4, tipRow) > at(img, 4, tipRow));
	}

	@Test
	public void mirrorWithoutAReadingDimsItsArrow()
	{
		byte[] img = MirrorBars.render(-1, 0.3);
		assertEquals(MirrorBars.OFF_LEVEL, at(img, 4, 0));
		assertEquals(MirrorBars.ARROW_LEVEL, at(img, 4, Frame.HEIGHT - 1));
	}

	@Test
	public void compositorMirrorsUploadOverDownload()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		SystemStats stats = m ->
		{
			switch (m)
			{
				case NETWORK_UP:
					return new Reading(0.2, 20, "up", true);
				case NETWORK_DOWN:
					return new Reading(0.7, 70, "down", true);
				default:
					return Reading.unavailable("none");
			}
		};
		Compositor c = new Compositor(displays, settings, stats, clock);
		settings.setSource(Side.LEFT, Source.MIRROR_NETWORK);
		settings.setSource(Side.RIGHT, Source.MIRROR_DISK);
		c.tick();
		assertArrayEquals(MirrorBars.render(0.2, 0.7), c.snapshot().left);
		assertArrayEquals(MirrorBars.render(-1, -1), c.snapshot().right);
	}

	// ---- per-core and read/write readings from Linux -------------------------------------

	@Test
	public void perCoreLoadsComeFromProcStat() throws IOException
	{
		Path sys = Files.createTempDirectory("sys");
		Path proc = Files.createTempDirectory("proc");
		LinuxStats s = new LinuxStats(sys, proc, f -> Files.readString(f, StandardCharsets.US_ASCII), () -> 5_000,
			() -> null);
		Files.writeString(proc.resolve("stat"), "cpu  200 0 200 1600 0 0 0 0 0 0\n"
			+ "cpu0 100 0 100 800 0 0 0 0 0 0\n"
			+ "cpu1 100 0 100 800 0 0 0 0 0 0\n"
			+ "intr 12345\n");
		s.poll();
		assertEquals(0, s.coreLoads().length);
		// cpu0: 100 busy of 100 more jiffies; cpu1: 25 busy, 50 idle, 25 iowait (counted as idle).
		Files.writeString(proc.resolve("stat"), "cpu  ...\n"
			+ "cpu0 150 0 150 800 0 0 0 0 0 0\n"
			+ "cpu1 110 0 115 850 25 0 0 0 0 0\n");
		s.poll();
		double[] loads = s.coreLoads();
		assertEquals(2, loads.length);
		assertEquals(1.0, loads[0], 1e-9);
		assertEquals(0.25, loads[1], 1e-9);
	}

	@Test
	public void diskReadAndWriteAreSeparateReadings() throws IOException
	{
		Path sys = Files.createTempDirectory("sys");
		Path proc = Files.createTempDirectory("proc");
		long[] now = {1_000_000};
		LinuxStats s = new LinuxStats(sys, proc, f -> Files.readString(f, StandardCharsets.US_ASCII), () -> now[0],
			() -> null);
		Files.createDirectories(sys.resolve("block/nvme0n1/device"));
		Files.writeString(proc.resolve("diskstats"), " 259 0 nvme0n1 100 0 2000 0 50 0 1000 0 0 0 0\n");
		s.poll();
		now[0] += 1000;
		// 1500 sectors read (768,000 bytes) and 500 written (256,000 bytes) in a second.
		Files.writeString(proc.resolve("diskstats"), " 259 0 nvme0n1 100 0 3500 0 50 0 1500 0 0 0 0\n");
		s.poll();
		Reading read = s.read(Metric.DISK_READ);
		Reading write = s.read(Metric.DISK_WRITE);
		assertTrue(read.text, read.text.startsWith("Read "));
		assertTrue(write.text, write.text.startsWith("Write "));
		assertEquals(77, read.digits);
		assertEquals(26, write.digits);
	}
}
