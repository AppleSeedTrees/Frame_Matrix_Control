package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class HelperTest
{
	/** Records every command written, one entry per write. */
	static final class FakeLink implements SerialLink
	{
		final String name;
		final List<byte[]> writes = new ArrayList<>();

		FakeLink(String name)
		{
			this.name = name;
		}

		@Override
		public void write(byte[] data)
		{
			writes.add(data.clone());
		}

		@Override
		public byte[] read(int max, int timeoutMs)
		{
			return new byte[]{0, 0x21, 0};
		}

		@Override
		public String name()
		{
			return name;
		}

		@Override
		public void close()
		{
		}
	}

	@Test
	public void shadingKeepsOffOffAndLitAtLeastFloor()
	{
		Shading s = Shading.defaults();
		assertEquals(0, s.map(0));
		assertEquals(3, s.map(1));
		assertEquals(51, s.map(255));
		for (int v = 2; v <= 255; v++)
		{
			assertTrue("monotonic at " + v, s.map(v) >= s.map(v - 1));
		}
	}

	@Test
	public void shadingIsGammaShaped()
	{
		Shading s = Shading.defaults();
		// Half the logical level is far below half the peak with gamma 2.2.
		assertTrue(s.map(128) < 20);
	}

	@Test
	public void frameRoundTrip()
	{
		byte[] data = new byte[Frame.SIZE];
		data[0] = 'L';
		data[1] = 'M';
		data[2] = 1;
		data[3] = 40;
		data[4] = 1;
		data[Frame.HEADER] = 7;
		data[Frame.HEADER + Frame.PIXELS] = 9;
		Frame f = Frame.parse(data);
		assertEquals(40, f.peak());
		assertTrue(f.swap());
		// Swapped: LEFT gets the right image.
		assertEquals(9, f.imageFor(Side.LEFT)[0]);
		assertEquals(7, f.imageFor(Side.RIGHT)[0]);
	}

	@Test(expected = IllegalArgumentException.class)
	public void frameRejectsWrongSize()
	{
		Frame.parse(new byte[10]);
	}

	@Test
	public void deviceSendsOneCommandPerWrite() throws IOException
	{
		FakeLink link = new FakeLink("/dev/ttyACM0");
		MatrixDevice d = new MatrixDevice(link, "A");
		byte[] img = new byte[Frame.PIXELS];
		img[Frame.index(2, 5)] = (byte) 255;
		assertTrue(d.show(img, Shading.defaults(), false));
		assertEquals(10, link.writes.size());
		byte[] col2 = link.writes.get(2);
		assertEquals(0x32, col2[0] & 0xFF);
		assertEquals(0xAC, col2[1] & 0xFF);
		assertEquals(0x07, col2[2]);
		assertEquals(2, col2[3]);
		assertEquals(4 + Frame.HEIGHT, col2.length);
		assertEquals(51, col2[4 + 5] & 0xFF);
		assertArrayEquals(new byte[]{0x32, (byte) 0xAC, 0x08}, link.writes.get(9));

		// Same image again: nothing written unless forced.
		assertFalse(d.show(img, Shading.defaults(), false));
		assertEquals(10, link.writes.size());
		assertTrue(d.show(img, Shading.defaults(), true));
		assertEquals(20, link.writes.size());
	}

	@Test
	public void sideMapDefaultsFirstPortToRight() throws IOException
	{
		Path tmp = Files.createTempFile("sides", ".properties");
		Files.delete(tmp);
		SideMap map = new SideMap(tmp);
		MatrixDevice a = new MatrixDevice(new FakeLink("/dev/ttyACM0"), "AAA");
		MatrixDevice b = new MatrixDevice(new FakeLink("/dev/ttyACM1"), "BBB");
		Map<Side, MatrixDevice> m = map.assign(Arrays.asList(b, a));
		assertEquals(a, m.get(Side.RIGHT));
		assertEquals(b, m.get(Side.LEFT));

		map.saveSwapped(m);
		Map<Side, MatrixDevice> m2 = new SideMap(tmp).assign(Arrays.asList(a, b));
		assertEquals(a, m2.get(Side.LEFT));
		assertEquals(b, m2.get(Side.RIGHT));
		Files.deleteIfExists(tmp);
	}

	@Test
	public void identifyGlyphsLightSomething()
	{
		int lit = 0;
		for (byte v : Glyphs.bigLetter('L'))
		{
			if (v != 0)
			{
				lit++;
			}
		}
		assertTrue(lit > 20);
	}
}
