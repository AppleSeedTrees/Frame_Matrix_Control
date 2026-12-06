package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class DisplaysTest
{
	private static int litCount(byte[] img)
	{
		int n = 0;
		for (byte b : img)
		{
			if (b != 0)
			{
				n++;
			}
		}
		return n;
	}

	private static int topLitRow(byte[] img)
	{
		for (int y = 0; y < Frame.HEIGHT; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				if (img[Frame.index(x, y)] != 0)
				{
					return y;
				}
			}
		}
		return Frame.HEIGHT;
	}

	@Test
	public void flameBarGrowsWithLoad()
	{
		int previous = -1;
		for (double load = 0; load <= 1.0; load += 0.2)
		{
			// Average over a second of animation, since the flames flicker.
			int lit = 0;
			for (int f = 0; f < 10; f++)
			{
				lit += litCount(FlameBar.render(load, f / 10.0));
			}
			assertTrue("load " + load, lit > previous);
			previous = lit;
		}
		// Idle: only a low flicker along the bottom.
		assertTrue(topLitRow(FlameBar.render(0, 3.0)) > Frame.HEIGHT / 2);
		// Full: the flames reach into the headroom above the bar.
		assertTrue(topLitRow(FlameBar.render(1.0, 3.0)) < FlameBar.HEADROOM);
	}

	@Test
	public void flameBarFlickersButTheBodyHolds()
	{
		byte[] a = FlameBar.render(0.6, 1.0);
		byte[] b = FlameBar.render(0.6, 1.25);
		assertFalse(Arrays.equals(a, b));
		// Well inside the bar, every pixel is lit in both frames.
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			assertTrue(a[Frame.index(x, Frame.HEIGHT - 3)] != 0);
			assertTrue(b[Frame.index(x, Frame.HEIGHT - 3)] != 0);
		}
	}

	@Test
	public void flameBarIsRepeatable()
	{
		assertTrue(Arrays.equals(FlameBar.render(0.7, 2.5), FlameBar.render(0.7, 2.5)));
	}

	@Test
	public void dashSegmentsWidenToTheLeftAsTheyClimb()
	{
		assertEquals(1, DashMeter.segmentLength(0));
		assertEquals(Frame.WIDTH, DashMeter.segmentLength(DashMeter.SEGMENTS - 1));
		for (int i = 1; i < DashMeter.SEGMENTS; i++)
		{
			assertTrue(DashMeter.segmentLength(i) >= DashMeter.segmentLength(i - 1));
		}
		byte[] img = DashMeter.render(1.0, 0);
		// Every segment touches the right edge.
		for (int i = 0; i < DashMeter.SEGMENTS; i++)
		{
			int y = Frame.HEIGHT - 1 - 2 * i;
			assertTrue(img[Frame.index(Frame.WIDTH - 1, y)] != 0);
			int len = DashMeter.segmentLength(i);
			if (len < Frame.WIDTH)
			{
				assertEquals(0, img[Frame.index(Frame.WIDTH - 1 - len, y)]);
			}
		}
	}

	@Test
	public void dashLightsSegmentsByUseAndGhostsTheRest()
	{
		assertEquals(0, DashMeter.litSegments(0));
		assertEquals(DashMeter.SEGMENTS, DashMeter.litSegments(1));
		byte[] img = DashMeter.render(0.5, 0);
		int lit = DashMeter.litSegments(0.5);
		int litY = Frame.HEIGHT - 1 - 2 * (lit - 1);
		int ghostY = Frame.HEIGHT - 1 - 2 * lit;
		assertTrue((img[Frame.index(Frame.WIDTH - 1, litY)] & 0xFF) > 100);
		assertEquals(1, img[Frame.index(Frame.WIDTH - 1, ghostY)]);
	}

	@Test
	public void dashShowsThePercentAndBlinksWhenNearlyFull()
	{
		byte[] fifty = DashMeter.render(0.5, 0);
		byte[] expected = new byte[Frame.PIXELS];
		Digits.drawPair(expected, 50, 0, 2, 255);
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < 10; y++)
			{
				assertEquals(expected[Frame.index(x, y)], fifty[Frame.index(x, y)]);
			}
		}
		assertFalse(Arrays.equals(DashMeter.render(0.95, 0.0), DashMeter.render(0.95, 0.5)));
		assertTrue(Arrays.equals(DashMeter.render(0.5, 0.0), DashMeter.render(0.5, 0.5)));
	}
}
