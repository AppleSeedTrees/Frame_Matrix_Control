package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Fixes from Jay's hardware test of PR 3. */
public class FeedbackFixesTest
{
	private static Path tempSideFile() throws IOException
	{
		Path tmp = Files.createTempFile("sides", ".properties");
		Files.delete(tmp);
		return tmp;
	}

	private static void swapCheck(String serialA, String serialB) throws IOException
	{
		Path tmp = tempSideFile();
		MatrixDevice a = new MatrixDevice(new HelperTest.FakeLink("/dev/ttyACM0"), serialA);
		MatrixDevice b = new MatrixDevice(new HelperTest.FakeLink("/dev/ttyACM1"), serialB);
		List<MatrixDevice> both = Arrays.asList(a, b);
		SideMap map = new SideMap(tmp);
		Map<Side, MatrixDevice> before = map.assign(both);
		assertEquals(a, before.get(Side.RIGHT));

		map.saveSwapped(before);
		Map<Side, MatrixDevice> after = map.assign(both);
		assertEquals(a, after.get(Side.LEFT));
		assertEquals(b, after.get(Side.RIGHT));
		// And it is remembered after a restart.
		Map<Side, MatrixDevice> restarted = new SideMap(tmp).assign(both);
		assertEquals(a, restarted.get(Side.LEFT));
		Files.deleteIfExists(tmp);
	}

	@Test
	public void swapWorksWhenModulesHaveNoSerialNumber() throws IOException
	{
		swapCheck("", "");
	}

	@Test
	public void swapWorksWhenModulesShareASerialNumber() throws IOException
	{
		swapCheck("FRAKDEAM0000000000", "FRAKDEAM0000000000");
	}

	@Test
	public void swapStillUsesDistinctSerialNumbers() throws IOException
	{
		swapCheck("AAA", "BBB");
	}

	@Test
	public void swapButtonFlipsTheRunningModules() throws IOException
	{
		Path tmp = tempSideFile();
		HelperTest.FakeLink la = new HelperTest.FakeLink("/dev/ttyACM0");
		HelperTest.FakeLink lb = new HelperTest.FakeLink("/dev/ttyACM1");
		List<MatrixDevice> found = new ArrayList<>(Arrays.asList(new MatrixDevice(la, ""), new MatrixDevice(lb, "")));
		DisplayManager dm = new DisplayManager(() -> found, new SideMap(tmp));
		dm.rescan();
		assertEquals("/dev/ttyACM0", dm.ports().get(Side.RIGHT));
		dm.swapSides();
		// swapSides runs on the I/O thread; status() waits for it to get there.
		dm.status();
		assertEquals("/dev/ttyACM0", dm.ports().get(Side.LEFT));
		assertEquals("/dev/ttyACM1", dm.ports().get(Side.RIGHT));
		dm.close();
		Files.deleteIfExists(tmp);
	}

	@Test
	public void unchangingImageIsResentBeforeTheFirmwareSleeps() throws IOException
	{
		HelperTest.FakeLink link = new HelperTest.FakeLink("/dev/ttyACM0");
		List<MatrixDevice> found = new ArrayList<>(Arrays.asList(new MatrixDevice(link, "AAA")));
		DisplayManager dm = new DisplayManager(() -> found, new SideMap(null));
		long[] now = {1_000_000};
		dm.clock = () -> now[0];
		dm.rescan();
		byte[] img = new byte[Frame.PIXELS];
		img[0] = (byte) 200;
		Frame frame = new Frame(img, img, 0, false);

		dm.apply(frame);
		int afterFirst = link.writes.size();
		// The same image every 100 ms for 59 s, like the memory display when nothing changes.
		int resends = 0;
		int last = afterFirst;
		for (int i = 0; i < 590; i++)
		{
			now[0] += 100;
			dm.apply(frame);
			if (i % 10 == 0)
			{
				dm.tick();
			}
			if (link.writes.size() > last)
			{
				resends++;
				last = link.writes.size();
			}
		}
		assertTrue("resent " + resends + " times in 59 s", resends >= 2);
		dm.close();
	}

	@Test
	public void litDashboardSegmentsAreSolid()
	{
		byte[] img = DashMeter.render(1.0, 0);
		for (int i = 0; i < DashMeter.SEGMENTS; i++)
		{
			int y = Frame.HEIGHT - 1 - 2 * i;
			assertTrue((img[Frame.index(Frame.WIDTH - 1, y)] & 0xFF) > 100);
			assertTrue((img[Frame.index(Frame.WIDTH - 1, y - 1)] & 0xFF) > 100);
		}
		// Unlit segments stay thin: one faint row, gap above.
		byte[] low = DashMeter.render(0.0, 0);
		assertEquals(1, low[Frame.index(Frame.WIDTH - 1, Frame.HEIGHT - 1)]);
		assertEquals(0, low[Frame.index(Frame.WIDTH - 1, Frame.HEIGHT - 2)]);
	}
}
