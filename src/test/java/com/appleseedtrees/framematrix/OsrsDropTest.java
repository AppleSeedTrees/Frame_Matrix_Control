package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

/** The XP drop rising from the bottom under the skill's symbol, and the dashboard not blinking at full Hitpoints. */
public class OsrsDropTest
{
	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	/** Highest lit row in the digit columns, ignoring the edge flash, or -1. */
	private static int topDigitRow(byte[] img, int from)
	{
		for (int y = from; y < Frame.HEIGHT - 1; y++)
		{
			for (int x = 3; x <= 5; x++)
			{
				if (at(img, x, y) > 0)
				{
					return y;
				}
			}
		}
		return -1;
	}

	@Test
	public void dropStartsAtTheBottomAndRises()
	{
		long late = (long) (GameAlerts.DROP_MS * GameAlerts.FADE_FROM) - 1;
		byte[] start = GameAlerts.xpDrop(null, 53, 0);
		int startRow = topDigitRow(start, 1);
		assertTrue("starts in the bottom rows, was " + startRow, startRow >= Frame.HEIGHT - Digits.HEIGHT);
		int before = startRow;
		for (long ms = 100; ms <= late; ms += 100)
		{
			int row = topDigitRow(GameAlerts.xpDrop(null, 53, ms), 1);
			assertTrue("keeps rising at " + ms + " ms", row <= before);
			before = row;
		}
		assertTrue("ends near the top", before <= 2);
		assertEquals(0, Arrays.stream(box(GameAlerts.xpDrop(null, 53, GameAlerts.DROP_MS))).sum());
	}

	@Test
	public void skillSymbolSitsOnTopAndTheNumberStaysUnderIt()
	{
		for (long ms = GameAlerts.FLASH_MS; ms < GameAlerts.DROP_MS * GameAlerts.FADE_FROM; ms += 100)
		{
			byte[] img = GameAlerts.xpDrop(null, 1234, "Woodcutting", ms);
			int lit = 0;
			for (int y = 1; y < SkillIcons.SIZE; y++)
			{
				for (int x = 1; x < Frame.WIDTH - 1; x++)
				{
					lit += at(img, x, y) > 0 ? 1 : 0;
				}
			}
			assertTrue("symbol shows at " + ms, lit > 5);
			for (int x = 1; x < Frame.WIDTH - 1; x++)
			{
				assertEquals("gap under the symbol stays dark at " + ms, 0, at(img, x, SkillIcons.SIZE));
			}
		}
		byte[] end = GameAlerts.xpDrop(null, 1234, "Woodcutting", (long) (GameAlerts.DROP_MS * GameAlerts.FADE_FROM));
		assertEquals(GameAlerts.ICON_ROWS, topDigitRow(end, GameAlerts.ICON_ROWS));
	}

	@Test
	public void bigDropsAndUnknownSkillsGoWithoutASymbol()
	{
		long ms = GameAlerts.FLASH_MS;
		assertTrue(Arrays.equals(GameAlerts.xpDrop(null, 12345, null, ms), GameAlerts.xpDrop(null, 12345, "Attack", ms)));
		assertTrue(Arrays.equals(GameAlerts.xpDrop(null, 40, null, ms), GameAlerts.xpDrop(null, 40, "Juggling", ms)));
		assertFalse(Arrays.equals(GameAlerts.xpDrop(null, 40, null, ms), GameAlerts.xpDrop(null, 40, "Attack", ms)));
	}

	@Test
	public void everySkillHasItsOwnSymbol()
	{
		String[] skills = {"Attack", "Strength", "Defence", "Ranged", "Prayer", "Magic", "Runecraft",
			"Construction", "Hitpoints", "Agility", "Herblore", "Thieving", "Crafting", "Fletching", "Slayer",
			"Hunter", "Mining", "Smithing", "Fishing", "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing"};
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (String s : skills)
		{
			assertTrue(s, SkillIcons.has(s));
			byte[] img = new byte[Frame.PIXELS];
			SkillIcons.draw(img, s, 0, 255);
			assertTrue(s + " is drawn", Arrays.stream(box(img)).sum() > 0);
			assertTrue(s + " differs from the others", seen.add(Arrays.toString(img)));
		}
		assertTrue(SkillIcons.has("woodcutting"));
		assertFalse(SkillIcons.has(null));
	}

	@Test
	public void dashboardBlinksOnlyWhereHighIsAWarning()
	{
		assertFalse(Metric.HITPOINTS.blinksWhenHigh());
		assertFalse(Metric.PRAYER.blinksWhenHigh());
		assertFalse(Metric.XP.blinksWhenHigh());
		assertFalse(Metric.BATTERY.blinksWhenHigh());
		assertTrue(Metric.MEMORY.blinksWhenHigh());
		assertTrue(Metric.CPU.blinksWhenHigh());
		// Full Hitpoints: the same picture whatever the time.
		assertTrue(Arrays.equals(DashMeter.render(1.0, 99, 0.0, false), DashMeter.render(1.0, 99, 0.5, false)));
		assertTrue(Arrays.equals(DashMeter.renderShort(1.0, 99, 0.0, 20, false), DashMeter.renderShort(1.0, 99, 0.5, 20, false)));
		// Memory still blinks.
		assertFalse(Arrays.equals(DashMeter.render(0.95, 95, 0.0, true), DashMeter.render(0.95, 95, 0.5, true)));
	}

	private static int[] box(byte[] img)
	{
		int[] out = new int[img.length];
		for (int i = 0; i < img.length; i++)
		{
			out[i] = img[i] & 0xFF;
		}
		return out;
	}
}
