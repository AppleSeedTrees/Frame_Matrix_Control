package com.appleseedtrees.framematrix;

import java.util.HashMap;
import java.util.Map;

/**
 * RuneLite extras drawn over whatever the modules show: an XP drop that rises
 * and fades after a flash when XP comes in, and a pulsing edge while Hitpoints
 * or Prayer is low.
 */
final class GameAlerts
{
	/** How long an XP drop stays on screen. */
	static final long DROP_MS = 2_200;
	/** The edge flash that opens a drop. */
	static final long FLASH_MS = 300;
	/** Rows the number climbs while it shows. */
	static final int RISE = 8;
	/** The rest of the picture is dimmed to this share while a drop shows, so the number reads. */
	static final double DIM_BEHIND = 0.25;
	static final int MAX_DIGITS = 5;
	static final double HP_HZ = 1.2;
	static final double PRAYER_HZ = 0.6;
	static final int PRAYER_LEVEL = 170;

	private GameAlerts()
	{
	}

	/** XP gained in one skill at one moment. */
	static final class XpDrop
	{
		final long amount;
		final String skill;
		final long at;

		XpDrop(long amount, String skill, long at)
		{
			this.amount = amount;
			this.skill = skill;
			this.at = at;
		}
	}

	/** Spots XP gains between two replies from the plugin. */
	static final class XpTracker
	{
		private Map<String, Long> last;

		/**
		 * @param xp   each skill's total XP now, or an empty map when logged out
		 * @return the gain since the last call, or null when there is none (or on the first call)
		 */
		XpDrop update(Map<String, Long> xp, long nowMs)
		{
			if (xp == null || xp.isEmpty())
			{
				last = null;
				return null;
			}
			XpDrop drop = null;
			if (last != null)
			{
				long total = 0;
				long most = 0;
				String skill = null;
				for (Map.Entry<String, Long> e : xp.entrySet())
				{
					Long before = last.get(e.getKey());
					if (before == null)
					{
						continue;
					}
					long gain = e.getValue() - before;
					if (gain > 0)
					{
						total += gain;
						if (gain > most)
						{
							most = gain;
							skill = e.getKey();
						}
					}
				}
				if (total > 0)
				{
					drop = new XpDrop(total, skill, nowMs);
				}
			}
			last = new HashMap<>(xp);
			return drop;
		}
	}

	/**
	 * Draw an XP drop over a picture: a short flash around the edge, then the
	 * number, one digit above the next, rising and fading.
	 *
	 * @param ms time since the drop
	 */
	static byte[] xpDrop(byte[] base, long amount, long ms)
	{
		byte[] img = new byte[Frame.PIXELS];
		if (base != null)
		{
			for (int i = 0; i < img.length; i++)
			{
				img[i] = (byte) Math.round((base[i] & 0xFF) * DIM_BEHIND);
			}
		}
		if (ms < FLASH_MS)
		{
			edge(img, (int) Math.round(255 * (1 - ms / (double) FLASH_MS)));
		}
		String digits = Long.toString(Math.min(99_999, Math.max(0, amount)));
		int height = digits.length() * (Digits.HEIGHT + 1) - 1;
		double t = Math.min(1, ms / (double) DROP_MS);
		double eased = 1 - (1 - t) * (1 - t);
		int top = (Frame.HEIGHT - height) / 2 + RISE / 2 - (int) Math.round(RISE * eased);
		int level = t < 0.6 ? 255 : (int) Math.round(255 * (1 - (t - 0.6) / 0.4));
		if (level <= 0)
		{
			return img;
		}
		int left = (Frame.WIDTH - Digits.WIDTH) / 2;
		for (int k = 0; k < digits.length(); k++)
		{
			int y = top + k * (Digits.HEIGHT + 1);
			if (y >= 0 && y + Digits.HEIGHT <= Frame.HEIGHT)
			{
				Digits.draw(img, digits.charAt(k) - '0', left, y, 1, level);
			}
		}
		return img;
	}

	/**
	 * A pulse along the module's edge: the whole border for low Hitpoints, the
	 * top and bottom rows, slower and softer, for low Prayer.
	 */
	static void pulse(byte[] img, double seconds, boolean lowHp, boolean lowPrayer)
	{
		if (lowHp)
		{
			double v = 0.5 + 0.5 * Math.sin(seconds * 2 * Math.PI * HP_HZ);
			edge(img, (int) Math.round(40 + 215 * v));
		}
		else if (lowPrayer)
		{
			double v = 0.5 + 0.5 * Math.sin(seconds * 2 * Math.PI * PRAYER_HZ);
			int level = (int) Math.round(20 + (PRAYER_LEVEL - 20) * v);
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				lift(img, x, 0, level);
				lift(img, x, Frame.HEIGHT - 1, level);
			}
		}
	}

	private static void edge(byte[] img, int level)
	{
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			lift(img, x, 0, level);
			lift(img, x, Frame.HEIGHT - 1, level);
		}
		for (int y = 0; y < Frame.HEIGHT; y++)
		{
			lift(img, 0, y, level);
			lift(img, Frame.WIDTH - 1, y, level);
		}
	}

	private static void lift(byte[] img, int x, int y, int level)
	{
		int i = Frame.index(x, y);
		if ((img[i] & 0xFF) < level)
		{
			img[i] = (byte) level;
		}
	}
}
