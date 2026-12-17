package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.Test;

/** Fixes from the code review in December 2026. */
public class ReviewFixesTest
{
	@Test
	public void settingsAreWrittenWholeWithNoTemporaryFileLeft() throws IOException
	{
		Path dir = Files.createTempDirectory("fmc-settings");
		Path file = dir.resolve("settings.properties");
		Settings s = new Settings(file);
		s.setBrightness(70);
		s.setContrast(40);
		Settings back = new Settings(file);
		assertEquals(70, back.brightness());
		assertEquals(40, back.contrast());
		try (Stream<Path> files = Files.list(dir))
		{
			assertEquals(1, files.count());
		}
	}

	@Test
	public void draggingASliderSavesOnlyWhenItIsLetGo() throws IOException
	{
		Path dir = Files.createTempDirectory("fmc-settings");
		Path file = dir.resolve("settings.properties");
		Settings s = new Settings(file);
		s.setBrightness(30);
		s.setSavingPaused(true);
		s.setBrightness(55);
		s.setBrightness(60);
		assertEquals(60, s.brightness());
		assertEquals(30, new Settings(file).brightness());
		s.setSavingPaused(false);
		assertEquals(60, new Settings(file).brightness());
	}

	@Test
	public void sideMapIsWrittenWhole() throws IOException
	{
		Path dir = Files.createTempDirectory("fmc-sides");
		Path file = dir.resolve("sides.properties");
		MatrixDevice a = new MatrixDevice(new HelperTest.FakeLink("/dev/ttyACM0"), "AAA");
		MatrixDevice b = new MatrixDevice(new HelperTest.FakeLink("/dev/ttyACM1"), "BBB");
		SideMap map = new SideMap(file);
		map.saveSwapped(map.assign(Arrays.asList(a, b)));
		assertTrue(Files.isRegularFile(file));
		try (Stream<Path> files = Files.list(dir))
		{
			assertEquals(1, files.count());
		}
	}

	@Test
	public void anErrorInTheDisplayLoopDoesNotStopIt()
	{
		DisplayManager dm = new DisplayManager(ArrayList::new, new SideMap(null));
		int[] calls = {0};
		dm.clock = () ->
		{
			calls[0]++;
			throw new IllegalStateException("test");
		};
		// Before the fix this threw, and the scheduler would have stopped calling tick for good.
		dm.tick();
		dm.tick();
		assertEquals(2, calls[0]);
		dm.close();
	}

	@Test
	public void rescanSkipsThePortsAlreadyOpen()
	{
		List<Set<String>> asked = new ArrayList<>();
		HelperTest.FakeLink link = new HelperTest.FakeLink("/dev/ttyACM0");
		List<MatrixDevice> first = new ArrayList<>(Arrays.asList(new MatrixDevice(link, "AAA")));
		DisplayManager dm = new DisplayManager(new SideMap(null), skip ->
		{
			asked.add(new HashSet<>(skip));
			return asked.size() == 1 ? first : new ArrayList<>();
		});
		dm.rescan();
		dm.rescan();
		assertTrue(asked.get(0).isEmpty());
		assertEquals(Set.of("/dev/ttyACM0"), asked.get(1));
		// The open module stays connected.
		assertEquals("/dev/ttyACM0", dm.ports().values().iterator().next());
		dm.close();
	}

	@Test
	public void portMustBeANumberFrom1To65535()
	{
		assertEquals(18765, FrameServer.parsePort("18765"));
		assertEquals(80, FrameServer.parsePort(" 80 "));
		assertEquals(-1, FrameServer.parsePort(null));
		assertEquals(-1, FrameServer.parsePort("abc"));
		assertEquals(-1, FrameServer.parsePort("0"));
		assertEquals(-1, FrameServer.parsePort("70000"));
	}

	@Test
	public void runeliteIsWantedOnlyWhenSomethingUsesIt()
	{
		Settings settings = new Settings(null);
		settings.setXpDrops(false);
		settings.setWarnPercent(0);
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setSource(Side.RIGHT, Source.MEMORY);
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> Reading.NONE, java.time.Clock.systemUTC());
		assertFalse(c.usesGame());
		settings.setSource(Side.RIGHT, Source.HITPOINTS);
		assertTrue(c.usesGame());
		settings.setSource(Side.RIGHT, Source.COMPACT);
		settings.setCompact(Side.RIGHT, 1, Metric.PRAYER);
		assertTrue(c.usesGame());
		settings.setCompact(Side.RIGHT, 1, Metric.CPU);
		settings.setCompact(Side.RIGHT, 0, Metric.MEMORY);
		assertFalse(c.usesGame());
		settings.setXpDrops(true);
		assertTrue(c.usesGame());
		settings.setXpDrops(false);
		settings.setWarnPercent(25);
		assertTrue(c.usesGame());
	}

	@Test
	public void windowsGpuTellsTheCardsApartByVideoMemory()
	{
		// The 780M reports 512 MB, the RX 7700S 8 GB; the order in the line doesn't matter.
		Map<Metric, Reading> r = WindowsGpu.parse("0x00000000_0x0000d1f2=37=8176=0;0x00000000_0x0000a1b2=12=512=1");
		assertEquals(37, r.get(Metric.GPU_DISCRETE).digits);
		assertEquals(12, r.get(Metric.GPU_INTEGRATED).digits);
		assertFalse(r.get(Metric.GPU_VRAM).available);
	}

	@Test
	public void windowsDgpuWithNothingUsingItShowsAsAsleep()
	{
		Map<Metric, Reading> r = WindowsGpu.parse("0x0_0x1=-1=8176=0;0x0_0x2=5=512=1");
		assertTrue(r.get(Metric.GPU_DISCRETE).asleep);
		assertEquals(5, r.get(Metric.GPU_INTEGRATED).digits);
	}

	@Test
	public void windowsGpuFallsBackToTheDesktopsCardWithoutMemorySizes()
	{
		Map<Metric, Reading> r = WindowsGpu.parse("0x0_0x1=60=-1=0;0x0_0x2=8=-1=1");
		assertEquals(60, r.get(Metric.GPU_DISCRETE).digits);
		assertEquals(8, r.get(Metric.GPU_INTEGRATED).digits);
	}

	@Test
	public void windowsSoftwareRendererIsIgnored()
	{
		// A card with no DirectX memory entry (Windows' own software renderer) beside two real ones.
		Map<Metric, Reading> r = WindowsGpu.parse("0x0_0x9=0=-1=1;0x0_0x1=20=8176=0;0x0_0x2=3=512=1");
		assertEquals(20, r.get(Metric.GPU_DISCRETE).digits);
		assertEquals(3, r.get(Metric.GPU_INTEGRATED).digits);
	}

	@Test
	public void windowsGpuWithOneCardOrNoneOrNonsense()
	{
		Map<Metric, Reading> one = WindowsGpu.parse("0x0_0x2=150=512=1");
		assertEquals(99, one.get(Metric.GPU_INTEGRATED).digits);
		assertEquals(1.0, one.get(Metric.GPU_INTEGRATED).fraction, 1e-9);
		assertFalse(one.get(Metric.GPU_DISCRETE).available);
		assertFalse(WindowsGpu.parse(WindowsGpu.NONE).get(Metric.GPU_INTEGRATED).available);
		assertFalse(WindowsGpu.parse("garbage;x=y").get(Metric.GPU_DISCRETE).available);
		assertFalse(WindowsGpu.parse(null).get(Metric.GPU_DISCRETE).available);
	}

	@Test
	public void windowsGpuScriptRunsEncodedInPowerShell()
	{
		List<String> cmd = WindowsGpu.command();
		assertEquals("powershell.exe", cmd.get(0));
		String script = new String(java.util.Base64.getDecoder().decode(cmd.get(cmd.size() - 1)),
			java.nio.charset.StandardCharsets.UTF_16LE);
		assertEquals(WindowsGpu.SCRIPT, script);
		assertTrue(script.contains("Win32_PerfFormattedData_GPUPerformanceCounters_GPUEngine"));
	}
}
