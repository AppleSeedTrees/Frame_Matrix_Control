package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/** The GPU readings and the GPU split display, against a fake sysfs tree. */
public class GpuTest
{
	private long now = 1_000_000;
	private final List<Path> reads = new ArrayList<>();
	private Path root;

	/** A fake /sys/class/drm with the Framework 16's two cards and a screen connector. */
	private Path framework16(String dgpuStatus, String dgpuBusy, String igpuBusy) throws IOException
	{
		root = Files.createTempDirectory("drm");
		Path dgpu = card("card1", "0x7480", "0", dgpuStatus, dgpuBusy);
		Files.writeString(dgpu.resolve("power/autosuspend_delay_ms"), "5000\n");
		card("card2", "0x15bf", "1", "active", igpuBusy);
		Files.createDirectories(root.resolve("card2-eDP-1"));
		return root;
	}

	private Path card(String name, String id, String bootVga, String status, String busy) throws IOException
	{
		Path device = root.resolve(name).resolve("device");
		Files.createDirectories(device.resolve("power"));
		Files.writeString(device.resolve("vendor"), "0x1002\n");
		Files.writeString(device.resolve("device"), id + "\n");
		Files.writeString(device.resolve("boot_vga"), bootVga + "\n");
		Files.writeString(device.resolve("power/runtime_status"), status + "\n");
		Files.writeString(device.resolve("gpu_busy_percent"), busy + "\n");
		return device;
	}

	private GpuStats stats()
	{
		return new GpuStats(root, file ->
		{
			reads.add(file);
			return Files.readString(file, StandardCharsets.US_ASCII);
		}, () -> now);
	}

	private List<Path> busyReadsOf(String card)
	{
		return reads.stream()
			.filter(p -> p.endsWith("gpu_busy_percent") && p.toString().contains(card))
			.collect(Collectors.toList());
	}

	@Test
	public void tellsTheCardsApartAndSkipsConnectors() throws IOException
	{
		framework16("active", "40", "7");
		List<GpuStats.Card> cards = stats().scan();
		assertEquals(2, cards.size());
		assertEquals("card1", cards.get(0).name);
		assertTrue(cards.get(0).discrete);
		assertFalse(cards.get(1).discrete);
	}

	@Test
	public void unknownCardsAreSortedByWhichOneStartedTheScreen() throws IOException
	{
		root = Files.createTempDirectory("drm");
		card("card0", "0x1234", "1", "active", "5");
		card("card1", "0x5678", "0", "active", "6");
		List<GpuStats.Card> cards = stats().scan();
		assertFalse(cards.get(0).discrete);
		assertTrue(cards.get(1).discrete);
	}

	@Test
	public void readsBothCardsWhenTheDiscreteOneIsAwake() throws IOException
	{
		framework16("active", "42", "7");
		GpuStats gpu = stats();
		gpu.poll();
		Reading d = gpu.read(Metric.GPU_DISCRETE);
		assertTrue(d.available);
		assertFalse(d.asleep);
		assertEquals(42, d.digits);
		assertEquals(0.42, d.fraction, 1e-9);
		assertEquals(7, gpu.read(Metric.GPU_INTEGRATED).digits);
	}

	@Test
	public void aSleepingDiscreteCardIsNeverRead() throws IOException
	{
		framework16("suspended", "99", "7");
		GpuStats gpu = stats();
		gpu.poll();
		gpu.poll();
		Reading d = gpu.read(Metric.GPU_DISCRETE);
		assertTrue(d.asleep);
		assertEquals(0, d.digits);
		assertEquals("dGPU asleep", Metric.GPU_DISCRETE.brief(d));
		// Only power/runtime_status was read; the card itself was left alone.
		assertTrue(busyReadsOf("card1").isEmpty());
		assertEquals(2, busyReadsOf("card2").size());
	}

	@Test
	public void anIdleDiscreteCardIsLeftAloneLongEnoughToSleep() throws IOException
	{
		framework16("active", "0", "3");
		GpuStats gpu = stats();
		gpu.poll();
		assertEquals(1, busyReadsOf("card1").size());
		// Within its 5 s autosuspend delay (plus a second), the card is not read again.
		for (int i = 0; i < 11; i++)
		{
			now += GpuStats.POLL_MS;
			gpu.poll();
		}
		assertEquals(1, busyReadsOf("card1").size());
		assertEquals(0, gpu.read(Metric.GPU_DISCRETE).digits);
		now += 1000;
		gpu.poll();
		assertEquals(2, busyReadsOf("card1").size());
	}

	@Test
	public void aBusyDiscreteCardIsReadEveryTime() throws IOException
	{
		framework16("active", "65", "3");
		GpuStats gpu = stats();
		for (int i = 0; i < 4; i++)
		{
			gpu.poll();
			now += GpuStats.POLL_MS;
		}
		assertEquals(4, busyReadsOf("card1").size());
	}

	@Test
	public void noCardsMeansNoReadings() throws IOException
	{
		root = Files.createTempDirectory("drm");
		GpuStats gpu = stats();
		gpu.poll();
		assertFalse(gpu.read(Metric.GPU_DISCRETE).available);
		assertFalse(gpu.read(Metric.GPU_INTEGRATED).available);
		root = root.resolve("missing");
		assertTrue(stats().scan().isEmpty());
	}

	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	@Test
	public void splitGrowsUpAndDownFromTheMiddle()
	{
		byte[] img = GpuSplit.render(1, false, 0.5);
		// dGPU full: rows 5..15 lit, with a dark gap on row 16.
		assertEquals(GpuSplit.DGPU_LEVEL, at(img, 0, GpuSplit.MIDDLE - 1));
		assertEquals(GpuSplit.DGPU_LEVEL, at(img, 8, GpuSplit.MIDDLE - GpuSplit.BAR_ROWS));
		assertEquals(0, at(img, 0, GpuSplit.MIDDLE));
		assertEquals(0, at(img, 0, GpuSplit.MIDDLE - GpuSplit.BAR_ROWS - 1));
		// iGPU half: 5.5 rows down from row 17; the sixth row is half lit.
		assertEquals(GpuSplit.IGPU_LEVEL, at(img, 4, 17));
		assertEquals(GpuSplit.IGPU_LEVEL, at(img, 4, 21));
		assertEquals(Math.round(GpuSplit.IGPU_LEVEL * 0.5), at(img, 4, 22));
		assertEquals(0, at(img, 4, 23));
		// Labels: D on top, I at the bottom.
		assertEquals(GpuSplit.LABEL, at(img, 3, 0));
		assertEquals(GpuSplit.LABEL, at(img, 4, Frame.HEIGHT - 3));
	}

	@Test
	public void asleepShowsADottedLineAndADimLabel()
	{
		byte[] img = GpuSplit.render(0.8, true, 0);
		for (int y = 0; y <= GpuSplit.MIDDLE - 1; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				assertTrue(at(img, x, y) <= GpuSplit.ASLEEP_LABEL);
			}
		}
		assertEquals(GpuSplit.ASLEEP_LINE, at(img, 0, GpuSplit.MIDDLE));
		assertEquals(0, at(img, 1, GpuSplit.MIDDLE));
		assertEquals(GpuSplit.ASLEEP_LABEL, at(img, 3, 0));
	}

	@Test
	public void compositorDrawsTheSplitFromBothReadings()
	{
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.GPU_SPLIT);
		settings.setSource(Side.RIGHT, Source.OFF);
		SystemStats stats = m -> m == Metric.GPU_DISCRETE ? Reading.asleep("asleep")
			: m == Metric.GPU_INTEGRATED ? new Reading(0.3, 30, "30", true) : Reading.unavailable("x");
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings, stats,
			new CompositorTest.TestClock());
		c.tick();
		assertEquals(GpuSplit.ASLEEP_LINE, at(c.snapshot().left, 0, GpuSplit.MIDDLE));
		assertEquals(GpuSplit.IGPU_LEVEL, at(c.snapshot().left, 0, GpuSplit.MIDDLE + 1));
		assertEquals(Source.GPU_DISCRETE, Source.parse("gpu_discrete", Source.APPS));
		assertTrue(Metric.GPU_INTEGRATED.isGpu());
		assertFalse(Metric.GPU_INTEGRATED.isGame());
	}

	@Test
	public void awakeCardReportsMemoryTemperatureAndPower() throws IOException
	{
		framework16("active", "40", "7");
		Path dev = root.resolve("card1/device");
		Files.writeString(dev.resolve("mem_info_vram_used"), "2000000000\n");
		Files.writeString(dev.resolve("mem_info_vram_total"), "8000000000\n");
		Path hw = dev.resolve("hwmon/hwmon5");
		Files.createDirectories(hw);
		Files.writeString(hw.resolve("temp1_input"), "65000\n");
		Files.writeString(hw.resolve("temp2_input"), "78000\n");
		Files.writeString(hw.resolve("power1_average"), "42500000\n");
		GpuStats gpu = stats();
		gpu.poll();
		assertEquals(25, gpu.read(Metric.GPU_VRAM).digits);
		assertEquals(65, gpu.read(Metric.GPU_TEMP).digits);
		assertTrue(gpu.read(Metric.GPU_TEMP).text.contains("78"));
		assertEquals(43, gpu.read(Metric.GPU_POWER).digits);
		assertEquals(0.425, gpu.read(Metric.GPU_POWER).fraction, 1e-9);
	}

	@Test
	public void sleepingCardIsNotReadForMemoryTemperatureOrPower() throws IOException
	{
		framework16("suspended", "0", "7");
		Path dev = root.resolve("card1/device");
		Files.writeString(dev.resolve("mem_info_vram_used"), "1\n");
		Files.createDirectories(dev.resolve("hwmon/hwmon5"));
		Files.writeString(dev.resolve("hwmon/hwmon5/temp1_input"), "50000\n");
		GpuStats gpu = stats();
		gpu.poll();
		for (Metric m : GpuStats.DISCRETE_METRICS)
		{
			assertTrue(gpu.read(m).asleep);
		}
		for (Path p : reads)
		{
			if (p.toString().contains("card1"))
			{
				assertFalse(p.toString(), p.toString().contains("mem_info") || p.toString().contains("hwmon"));
			}
		}
	}
}
