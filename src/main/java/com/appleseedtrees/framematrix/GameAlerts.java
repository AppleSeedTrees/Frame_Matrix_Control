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
	static final long DROP_MS = 2_600;
	/** The edge flash that opens a drop. */
	static final long FLASH_MS = 300;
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

	/** XP drop without a skill symbol. */
	static byte[] xpDrop(byte[] base, long amount, long ms)
	{
		return xpDrop(base, amount, null, ms);
	}

	/**
	 * Draw an XP drop over a picture: a short flash around the edge, the
	 * skill's symbol at the top, and the number, one digit above the next,
	 * rising from the bottom edge up to just under the symbol, then fading.
	 *
	 * @param skill the skill that gained the most XP, or null for no symbol
	 * @param ms    time since the drop
	 */
	static byte[] xpDrop(byte[] base, long amount, String skill, long ms)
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
		// The symbol sits at the top when the number still fits under it (up to four digits).
		boolean icon = SkillIcons.has(skill) && height <= Frame.HEIGHT - ICON_ROWS;
		int ceiling = icon ? ICON_ROWS : 0;
		double t = Math.min(1, ms / (double) DROP_MS);
		int level = t < FADE_FROM ? 255 : (int) Math.round(255 * (1 - (t - FADE_FROM) / (1 - FADE_FROM)));
		if (level <= 0)
		{
			return img;
		}
		// From the first digit showing at the bottom edge to the whole number just under the symbol.
		int startTop = Frame.HEIGHT - Digits.HEIGHT;
		int endTop = ceiling;
		// A steady climb, as XP drops do in the game.
		double rise = Math.min(1, t / FADE_FROM);
		int top = startTop - (int) Math.round((startTop - endTop) * rise);
		if (icon)
		{
			SkillIcons.draw(img, skill, 0, level);
		}
		int left = (Frame.WIDTH - Digits.WIDTH) / 2;
		for (int k = 0; k < digits.length(); k++)
		{
			drawDigitClipped(img, digits.charAt(k) - '0', left, top + k * (Digits.HEIGHT + 1), ceiling, level);
		}
		return img;
	}

	/** Rows at the top kept for the skill's symbol and the gap under it. */
	static final int ICON_ROWS = SkillIcons.SIZE + 1;
	/** Share of the drop spent rising; it fades out over the rest. */
	static final double FADE_FROM = 0.75;

	/** One digit, leaving out any row above {@code ceiling} or below the bottom edge. */
	private static void drawDigitClipped(byte[] img, int digit, int left, int top, int ceiling, int level)
	{
		byte[] glyph = new byte[Frame.PIXELS];
		Digits.draw(glyph, digit, left, 0, 1, 255);
		for (int y = 0; y < Digits.HEIGHT; y++)
		{
			int row = top + y;
			if (row < ceiling || row >= Frame.HEIGHT)
			{
				continue;
			}
			for (int x = left; x < left + Digits.WIDTH; x++)
			{
				if (glyph[Frame.index(x, y)] != 0)
				{
					img[Frame.index(x, row)] = (byte) level;
				}
			}
		}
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
