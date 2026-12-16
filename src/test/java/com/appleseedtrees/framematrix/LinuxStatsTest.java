package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.Test;

/** Battery, network, Wi-Fi, disk and CPU clock readings, against a fake /sys and /proc. */
public class LinuxStatsTest
{
	private long now = 1_000_000;
	private long[] space = {1_000_000_000_000L, 400_000_000_000L};
	private Path sys;
	private Path proc;

	private void write(Path file, String text) throws IOException
	{
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private LinuxStats stats() throws IOException
	{
		if (sys == null)
		{
			sys = Files.createTempDirectory("sys");
			proc = Files.createTempDirectory("proc");
		}
		return new LinuxStats(sys, proc, f -> Files.readString(f, StandardCharsets.US_ASCII), () -> now, () -> space);
	}

	private static String netDev(long wifiRx, long wifiTx, long dockerRx)
	{
		return "Inter-|   Receive                                                |  Transmit\n"
			+ " face |bytes    packets errs drop fifo frame compressed multicast|bytes    packets errs drop fifo colls carrier compressed\n"
			+ "    lo: 5000 10 0 0 0 0 0 0 5000 10 0 0 0 0 0 0\n"
			+ "wlp1s0: " + wifiRx + " 100 0 0 0 0 0 0 " + wifiTx + " 50 0 0 0 0 0 0\n"
			+ "docker0: " + dockerRx + " 100 0 0 0 0 0 0 " + dockerRx + " 50 0 0 0 0 0 0\n";
	}

	@Test
	public void batteryOnTheFramework16ReportsChargeAndWattsFromCurrentAndVoltage() throws IOException
	{
		LinuxStats s = stats();
		Path bat = sys.resolve("class/power_supply/BAT1");
		write(bat.resolve("type"), "Battery\n");
		write(bat.resolve("capacity"), "64\n");
		write(bat.resolve("status"), "Discharging\n");
		write(bat.resolve("current_now"), "1500000\n");
		write(bat.resolve("voltage_now"), "16000000\n");
		write(sys.resolve("class/power_supply/ACAD/type"), "Mains\n");
		s.poll();
		assertEquals(64, s.read(Metric.BATTERY).digits);
		assertTrue(s.read(Metric.BATTERY).text.contains("on battery"));
		assertEquals(24, s.read(Metric.BATTERY_POWER).digits);
		assertTrue(s.read(Metric.BATTERY_POWER).text.contains("from the battery"));
		assertEquals(64, s.dischargingPercent());

		write(bat.resolve("status"), "Charging\n");
		write(bat.resolve("power_now"), "45000000\n");
		s.poll();
		assertEquals(-1, s.dischargingPercent());
		assertEquals(45, s.read(Metric.BATTERY_POWER).digits);
		assertTrue(s.read(Metric.BATTERY_POWER).text.contains("charging"));
	}

	@Test
	public void noBatteryMeansDashes() throws IOException
	{
		LinuxStats s = stats();
		s.poll();
		assertFalse(s.read(Metric.BATTERY).available);
		assertFalse(s.read(Metric.WIFI).available);
		assertFalse(s.read(Metric.CPU_CLOCK).available);
		assertEquals(-1, s.dischargingPercent());
	}

	@Test
	public void downloadAndUploadCountOnlyRealAdapters() throws IOException
	{
		LinuxStats s = stats();
		Files.createDirectories(sys.resolve("class/net/wlp1s0/device"));
		Files.createDirectories(sys.resolve("class/net/docker0"));
		Files.createDirectories(sys.resolve("class/net/lo"));
		write(proc.resolve("net/dev"), netDev(1_000_000, 200_000, 5_000_000));
		s.poll();
		now += 1000;
		// One second later: 125 kB down (1 Mbit/s), 12.5 kB up (100 kbit/s); Docker's 5 MB doesn't count.
		write(proc.resolve("net/dev"), netDev(1_125_000, 212_500, 10_000_000));
		s.poll();
		assertEquals(1.0, s.read(Metric.NETWORK_DOWN).fraction, 1e-9);
		assertTrue(s.read(Metric.NETWORK_DOWN).text.startsWith("Down 1 Mbit/s"));
		assertTrue(s.read(Metric.NETWORK_UP).text.startsWith("Up 100 kbit/s"));
		assertTrue(LinuxStats.countAdapter(sys.resolve("class/net"), "wlp1s0"));
		assertFalse(LinuxStats.countAdapter(sys.resolve("class/net"), "docker0"));
		// Without /sys/class/net (Windows) every adapter counts.
		assertTrue(LinuxStats.countAdapter(sys.resolve("missing"), "Ethernet"));
	}

	@Test
	public void wifiSignalFromProcNetWireless() throws IOException
	{
		LinuxStats s = stats();
		write(proc.resolve("net/wireless"), "Inter-| sta-|   Quality        |   Discarded packets               | Missed | WE\n"
			+ " face | tus | link level noise |  nwid  crypt   frag  retry   misc | beacon | 22\n"
			+ "wlp1s0: 0000   56.  -54.  -256        0      0      0      0      0        0\n");
		s.poll();
		assertEquals(80, s.read(Metric.WIFI).digits);
		assertTrue(s.read(Metric.WIFI).text.contains("-54 dBm"));
	}

	@Test
	public void diskActivityCountsWholeDisksAndSpaceUsesTheHomeDisk() throws IOException
	{
		LinuxStats s = stats();
		Files.createDirectories(sys.resolve("block/nvme0n1/device"));
		Files.createDirectories(sys.resolve("block/dm-0"));
		String before = " 259 0 nvme0n1 100 0 2000 0 50 0 1000 0 0 0 0\n"
			+ " 259 1 nvme0n1p2 100 0 2000 0 50 0 1000 0 0 0 0\n"
			+ " 254 0 dm-0 100 0 2000 0 50 0 1000 0 0 0 0\n";
		write(proc.resolve("diskstats"), before);
		s.poll();
		now += 1000;
		// 1,024,000 bytes read and written on the disk in a second; the partition and LUKS lines repeat it.
		long r = 2000 + 1500;
		long w = 1000 + 500;
		write(proc.resolve("diskstats"), " 259 0 nvme0n1 100 0 " + r + " 0 50 0 " + w + " 0 0 0 0\n"
			+ " 259 1 nvme0n1p2 100 0 " + r + " 0 50 0 " + w + " 0 0 0 0\n"
			+ " 254 0 dm-0 100 0 " + r + " 0 50 0 " + w + " 0 0 0 0\n");
		s.poll();
		Reading io = s.read(Metric.DISK_IO);
		assertTrue(io.text, io.text.startsWith("1.0 MB/s of 5 MB/s"));
		assertEquals(20, io.digits);
		Reading used = s.read(Metric.DISK_SPACE);
		assertEquals(60, used.digits);
		assertEquals("400 GB free of 1 TB (60 % used)", used.text);
	}

	@Test
	public void cpuClockAveragesTheCoresAndNamesThePowerProfile() throws IOException
	{
		LinuxStats s = stats();
		long[] khz = {4_000_000, 2_000_000, 3_000_000, 3_000_000};
		for (int i = 0; i < khz.length; i++)
		{
			Path f = sys.resolve("devices/system/cpu/cpu" + i + "/cpufreq");
			write(f.resolve("scaling_cur_freq"), khz[i] + "\n");
			write(f.resolve("cpuinfo_max_freq"), "5000000\n");
		}
		write(sys.resolve("devices/system/cpu/cpufreq/policy0/x"), "not a cpu\n");
		write(sys.resolve("firmware/acpi/platform_profile"), "low-power\n");
		s.poll();
		Reading clock = s.read(Metric.CPU_CLOCK);
		assertEquals(30, clock.digits);
		assertEquals(0.6, clock.fraction, 1e-9);
		assertTrue(clock.text, clock.text.contains("3.0 GHz") && clock.text.contains("4.0 GHz")
			&& clock.text.endsWith("power save"));
		assertEquals("CPU clock 3000 MHz", Metric.CPU_CLOCK.brief(clock));
	}

	@Test
	public void batterySaverDimsOrTurnsOffBelowTheLevel()
	{
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.CPU);
		settings.setSource(Side.RIGHT, Source.CPU);
		int[] charge = {50};
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> new Reading(0.5, 50, "50", true), new CompositorTest.TestClock());
		c.setBattery(() -> charge[0]);
		int full = Settings.peakFor(settings.brightness());

		settings.setBatterySaver(BatterySaver.DIM);
		c.tick();
		assertEquals(full, c.snapshot().peak);
		charge[0] = 20;
		c.tick();
		assertEquals(full / 2, c.snapshot().peak);

		settings.setBatterySaver(BatterySaver.BLANK);
		c.tick();
		for (byte b : c.snapshot().left)
		{
			assertEquals(0, b);
		}
		// Plugged in again: back to normal.
		charge[0] = -1;
		c.tick();
		assertEquals(full, c.snapshot().peak);
		boolean lit = false;
		for (byte b : c.snapshot().left)
		{
			lit |= b != 0;
		}
		assertTrue(lit);
	}

	@Test
	public void localApiTurnsAwayOtherHostNames() throws IOException
	{
		FrameServer server = new FrameServer(0, new DisplayManager(ArrayList::new, new SideMap(null)),
			new FrameSink()
			{
				@Override
				public void submit(Frame frame)
				{
				}

				@Override
				public void clear()
				{
				}
			}, null);
		server.start();
		try
		{
			assertTrue(statusLine(server.port(), "evil.example:" + server.port()).contains(" 403 "));
			assertTrue(statusLine(server.port(), "127.0.0.1:" + server.port()).contains(" 200 "));
		}
		finally
		{
			server.close();
		}
	}

	private static String statusLine(int port, String host) throws IOException
	{
		try (java.net.Socket socket = new java.net.Socket(java.net.InetAddress.getLoopbackAddress(), port))
		{
			socket.setSoTimeout(5000);
			socket.getOutputStream().write(("GET /status HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n")
				.getBytes(StandardCharsets.US_ASCII));
			return new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream(),
				StandardCharsets.US_ASCII)).readLine();
		}
	}

	@Test
	public void localApiAcceptsOnlyItsOwnHostNames()
	{
		assertTrue(FrameServer.hostAllowed("127.0.0.1:18765", 18765));
		assertTrue(FrameServer.hostAllowed("localhost:18765", 18765));
		assertTrue(FrameServer.hostAllowed("[::1]:18765", 18765));
		assertTrue(FrameServer.hostAllowed("LOCALHOST", 18765));
		assertTrue(FrameServer.hostAllowed(null, 18765));
		assertFalse(FrameServer.hostAllowed("evil.example:18765", 18765));
		assertFalse(FrameServer.hostAllowed("127.0.0.1:80", 18765));
		assertFalse(FrameServer.hostAllowed("127.0.0.1.evil.example:18765", 18765));
	}
}
