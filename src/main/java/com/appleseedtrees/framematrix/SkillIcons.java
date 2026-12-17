package com.appleseedtrees.framematrix;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Small symbols for the RuneLite skills, 9 pixels square, shown at the top of
 * an XP drop. They are simple shapes drawn for this app (a sword, a heart, an
 * anvil and so on), not the game's own artwork.
 */
final class SkillIcons
{
	static final int SIZE = 9;

	private static final Map<String, String[]> ICONS = new HashMap<>();

	static
	{
		put("Attack",
			".......##",
			"......###",
			".....###.",
			".#..###..",
			"..####...",
			"...##....",
			"..####...",
			".##..#...",
			"##.......");
		put("Strength",
			".........",
			".........",
			"##.....##",
			"##.....##",
			"#########",
			"##.....##",
			"##.....##",
			".........",
			".........");
		put("Defence",
			"#########",
			"#...#...#",
			"#...#...#",
			"#########",
			"#...#...#",
			".#..#..#.",
			"..#.#.#..",
			"...###...",
			"....#....");
		put("Ranged",
			".##......",
			"#..#.....",
			"#...#..#.",
			"#....#..#",
			"#########",
			"#....#..#",
			"#...#..#.",
			"#..#.....",
			".##......");
		put("Prayer",
			"....#....",
			".#..#..#.",
			"..#.#.#..",
			"...###...",
			"#########",
			"...###...",
			"..#.#.#..",
			".#..#..#.",
			"....#....");
		put("Magic",
			"......#..",
			".....###.",
			"......#.#",
			".....#...",
			"....#....",
			"...#.....",
			"..#......",
			".#.......",
			"#........");
		put("Runecraft",
			"..#####..",
			".#.....#.",
			"#...#...#",
			"#..###..#",
			"#...#...#",
			"#...#...#",
			"#.......#",
			".#.....#.",
			"..#####..");
		put("Construction",
			"....#....",
			"...#.#...",
			"..#...#..",
			".#.....#.",
			"#########",
			".#.....#.",
			".#.##..#.",
			".#.##..#.",
			".#######.");
		put("Hitpoints",
			".........",
			".##...##.",
			"#########",
			"#########",
			"#########",
			".#######.",
			"..#####..",
			"...###...",
			"....#....");
		put("Agility",
			".....##..",
			".....##..",
			"...####..",
			"..#.##.#.",
			"....##...",
			"...#..#..",
			"..#....#.",
			".#......#",
			".........");
		put("Herblore",
			"...###...",
			"....#....",
			"....#....",
			"...###...",
			"..#...#..",
			".#.....#.",
			".#######.",
			".#######.",
			"..#####..");
		put("Thieving",
			"...#.#...",
			"....#....",
			"...###...",
			"..#...#..",
			".#.....#.",
			"#...#...#",
			"#..###..#",
			"#...#...#",
			".#######.");
		put("Crafting",
			".........",
			"..#####..",
			".#.#.#.#.",
			"#########",
			".#..#..#.",
			"..#.#.#..",
			"...###...",
			"....#....",
			".........");
		put("Fletching",
			".....####",
			".......##",
			"......#.#",
			".....#..#",
			"....#....",
			"#.##.....",
			".###.....",
			".##......",
			"#.#......");
		put("Slayer",
			"..#####..",
			".#######.",
			"##..#..##",
			"##..#..##",
			"#########",
			".###.###.",
			"..#####..",
			"..#.#.#..",
			".........");
		put("Hunter",
			".#.....#.",
			".#..#..#.",
			"....#....",
			"#.......#",
			"..#####..",
			".#######.",
			".#######.",
			"..##.##..",
			".........");
		put("Mining",
			"...####..",
			".......#.",
			".....#..#",
			"....#...#",
			"...#.....",
			"..#......",
			".#.......",
			"#........",
			".........");
		put("Smithing",
			".........",
			"#########",
			".#######.",
			"...###...",
			"...###...",
			"..#####..",
			".#######.",
			".........",
			".........");
		put("Fishing",
			".........",
			"...####..",
			"#.#....#.",
			"##...#..#",
			"#.#.....#",
			"..#....#.",
			"...####..",
			".........",
			".........");
		put("Cooking",
			".#..#..#.",
			"#..#..#..",
			".#..#..#.",
			".........",
			"#########",
			".#######.",
			".#######.",
			".#######.",
			"..#####..");
		put("Firemaking",
			"....#....",
			"....##...",
			"...###...",
			"..####.#.",
			".######..",
			".#######.",
			"##.###.##",
			"#..#.#..#",
			".#######.");
		put("Woodcutting",
			"..##.#...",
			".#####...",
			"######...",
			".#####...",
			"..##.#...",
			".....#...",
			".....#...",
			".....#...",
			".....#...");
		put("Farming",
			".##...##.",
			"#..#.#..#",
			".#..#..#.",
			"....#....",
			"....#....",
			"....#....",
			".#######.",
			"..#####..",
			"...###...");
		put("Sailing",
			"....#....",
			"....##...",
			"....###..",
			"....####.",
			"....#####",
			"....#....",
			"#########",
			".#######.",
			"..#####..");
	}

	private SkillIcons()
	{
	}

	private static void put(String skill, String... rows)
	{
		if (rows.length != SIZE)
		{
			throw new IllegalStateException(skill + " icon has " + rows.length + " rows");
		}
		for (String r : rows)
		{
			if (r.length() != SIZE)
			{
				throw new IllegalStateException(skill + " icon has a row of " + r.length());
			}
		}
		ICONS.put(skill.toLowerCase(Locale.ROOT), rows);
	}

	/** True when there is a symbol for this skill name, as the plugin spells it ("Woodcutting"). */
	static boolean has(String skill)
	{
		return skill != null && ICONS.containsKey(skill.toLowerCase(Locale.ROOT));
	}

	/** The skills that have a symbol. Package-private for tests. */
	static java.util.Set<String> skills()
	{
		return ICONS.keySet();
	}

	/** Draw the skill's symbol with its top edge on row {@code top}. Unknown skills draw nothing. */
	static void draw(byte[] img, String skill, int top, int level)
	{
		if (!has(skill))
		{
			return;
		}
		String[] rows = ICONS.get(skill.toLowerCase(Locale.ROOT));
		for (int y = 0; y < SIZE; y++)
		{
			int row = top + y;
			if (row < 0 || row >= Frame.HEIGHT)
			{
				continue;
			}
			for (int x = 0; x < SIZE; x++)
			{
				if (rows[y].charAt(x) == '#')
				{
					img[Frame.index(x, row)] = (byte) level;
				}
			}
		}
	}
}
