package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JComboBox;

import org.junit.Test;

/** The window's grouped menus, the Time and weather group, and the town search. */
public class LayoutTest
{
	@Test
	public void everyStyleIsInExactlyOneGroup()
	{
		Map<String, List<Style>> groups = GroupedCombo.styleGroups();
		assertEquals(List.of("Classic", "Animated bars", "Drawn bars", "Still bars"), new ArrayList<>(groups.keySet()));
		Set<Style> seen = new HashSet<>();
		for (List<Style> g : groups.values())
		{
			for (Style s : g)
			{
				assertTrue("twice: " + s, seen.add(s));
			}
		}
		assertEquals(Style.values().length, seen.size());
		assertEquals(10, groups.get("Still bars").size());
	}

	@Test
	public void everyClockIsInExactlyOneGroup()
	{
		Set<ClockStyle> seen = new HashSet<>();
		for (List<ClockStyle> g : GroupedCombo.clockGroups().values())
		{
			for (ClockStyle s : g)
			{
				assertTrue("twice: " + s, seen.add(s));
			}
		}
		assertEquals(ClockStyle.values().length, seen.size());
	}

	@Test
	public void aHeaderCantBeChosen()
	{
		List<Style> picked = new ArrayList<>();
		JComboBox<Object> box = GroupedCombo.of(GroupedCombo.styleGroups(), Style.DASHBOARD, Style.class, picked::add);
		assertEquals(Style.DASHBOARD, box.getSelectedItem());
		// Choosing the "Still bars" header lands on the first still bar.
		for (int i = 0; i < box.getItemCount(); i++)
		{
			if (box.getItemAt(i) instanceof GroupedCombo.Header && box.getItemAt(i).toString().equals("Still bars"))
			{
				box.setSelectedIndex(i);
				break;
			}
		}
		assertEquals(Style.PILLAR, box.getSelectedItem());
		assertEquals(List.of(Style.PILLAR), picked);
	}

	@Test
	public void clocksDatesAndWeatherHaveTheirOwnGroup()
	{
		assertEquals(List.of(Source.CLOCK, Source.DATE, Source.WEATHER), Source.Category.TIME.sources());
		assertEquals(List.of(Source.OFF), Source.Category.OTHER.sources());
		assertEquals("Time and weather", Source.Category.TIME.toString());
	}

	@Test
	public void readsTheTownSearch()
	{
		String json = "{\"results\":[{\"id\":1,\"name\":\"Lyon\",\"latitude\":45.75,\"longitude\":4.85,"
			+ "\"country\":\"France\",\"admin1\":\"Auvergne-Rhone-Alpes\"},"
			+ "{\"id\":2,\"name\":\"Lyon\",\"latitude\":34.4,\"longitude\":-89.2,\"country\":\"United States\",\"admin1\":\"Mississippi\"},"
			+ "{\"id\":3,\"name\":\"Nowhere\"}],\"generationtime_ms\":0.5}";
		List<Geocoder.Place> places = Geocoder.parse(json);
		assertEquals(2, places.size());
		assertEquals("Lyon, Auvergne-Rhone-Alpes, France", places.get(0).label());
		assertEquals(-89.2, places.get(1).longitude(), 1e-9);
		assertTrue(Geocoder.parse("{\"generationtime_ms\":0.5}").isEmpty());
		assertTrue(Geocoder.url("Saint Gallen").endsWith("name=Saint+Gallen"));
	}

	@Test
	public void thePlaceNameIsKeptWithTheLocation() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		s.setLocation(45.75, 4.85, "Lyon, France");
		assertEquals("Lyon, France", new Settings(file).placeName());
		s.setLocation(45.8, 4.9);
		assertEquals("", new Settings(file).placeName());
		s.setLocation(Double.NaN, Double.NaN, "Lyon");
		assertEquals("", new Settings(file).placeName());
	}
}
