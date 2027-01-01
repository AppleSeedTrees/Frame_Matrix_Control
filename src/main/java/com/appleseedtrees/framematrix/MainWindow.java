package com.appleseedtrees.framematrix;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/**
 * The app's window: a live preview of both modules, what each side shows, and
 * tabs under them: Display, Time and weather, OSRS, Animations, and Timer and alarm. Closing it hides it; the displays keep
 * running until Quit.
 */
final class MainWindow extends JFrame
{
	private final Compositor compositor;
	private final DisplayManager displays;
	private final Settings settings;
	private final Runnable quit;

	private final Map<Side, MatrixPreview> previews = new EnumMap<>(Side.class);
	private final Map<Side, JLabel> portLabels = new EnumMap<>(Side.class);
	private final Map<Side, JLabel> readingLabels = new EnumMap<>(Side.class);
	private final Map<Side, JComboBox<Object>> stylePickers = new EnumMap<>(Side.class);
	/** Under the clock and weather looks: where the app thinks you are. */
	private final Map<Side, java.util.List<JLabel>> placeNotes = new EnumMap<>(Side.class);
	/** Beside "Auto: rotate readings": how long each reading shows. */
	private final Map<Side, javax.swing.JSpinner> autoSpinners = new EnumMap<>(Side.class);
	private final JLabel weatherStatusLabel = new JLabel(" ");
	private final JLabel sunStatusLabel = new JLabel(" ");
	private final JLabel brightnessLabel = new JLabel();
	private final JLabel contrastLabel = new JLabel();
	private final javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
	private static final int TIMER_TAB = 4;
	private final JLabel appStatus = new JLabel("No app is sending images right now.");
	private boolean shownOnce;
	private final java.util.function.Supplier<String> gameStatus;
	private final JLabel gameLabel = new JLabel(" ");
	private final java.util.function.Supplier<String> lightStatus;
	private final JLabel lightLabel = new JLabel(" ");
	private final JLabel timerStatus = new JLabel(" ");
	private final JButton timerPause = new JButton("Pause");
	private final JButton timerCancel = new JButton("Cancel");
	private final JLabel alarmStatus = new JLabel(" ");
	private final JButton alarmSnooze = new JButton("Snooze 9 min");
	private final JButton alarmStop = new JButton("Stop alarm");
	private final JLabel soundStatus = new JLabel(" ");
	private final AnimationLibrary library;

	/** A drawn animation in a menu, set apart from the built-in ones. */
	static final class Drawn
	{
		final CustomAnimation animation;

		Drawn(CustomAnimation animation)
		{
			this.animation = animation;
		}

		@Override
		public boolean equals(Object o)
		{
			return o instanceof Drawn && ((Drawn) o).animation.name().equalsIgnoreCase(animation.name());
		}

		@Override
		public int hashCode()
		{
			return animation.name().toLowerCase().hashCode();
		}

		@Override
		public String toString()
		{
			return "Mine: " + animation.name();
		}
	}

	MainWindow(Compositor compositor, DisplayManager displays, Settings settings,
		java.util.function.Supplier<String> gameStatus, Runnable quit)
	{
		this(compositor, displays, settings, gameStatus, () -> " ", quit);
	}

	MainWindow(Compositor compositor, DisplayManager displays, Settings settings,
		java.util.function.Supplier<String> gameStatus, java.util.function.Supplier<String> lightStatus,
		Runnable quit)
	{
		this(compositor, displays, settings, gameStatus, lightStatus, new AnimationLibrary(null), quit);
	}

	MainWindow(Compositor compositor, DisplayManager displays, Settings settings,
		java.util.function.Supplier<String> gameStatus, java.util.function.Supplier<String> lightStatus,
		AnimationLibrary library, Runnable quit)
	{
		super("Frame Matrix Control");
		this.library = library;
		this.gameStatus = gameStatus;
		this.lightStatus = lightStatus;
		this.compositor = compositor;
		this.displays = displays;
		this.settings = settings;
		this.quit = quit;
		setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);

		JPanel content = new JPanel(new BorderLayout(0, 12));
		content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

		JPanel sides = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(0, 12, 0, 12);
		c.anchor = GridBagConstraints.NORTH;
		c.gridy = 0;
		sides.add(sidePanel(Side.LEFT), c);
		sides.add(sidePanel(Side.RIGHT), c);
		content.add(sides, BorderLayout.CENTER);
		content.add(controls(), BorderLayout.SOUTH);
		setContentPane(content);
		pack();
		setLocationRelativeTo(null);

		Timer refresh = new Timer(100, e -> refresh());
		refresh.start();
		refresh();
	}

	private JPanel sidePanel(Side side)
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = GridBagConstraints.RELATIVE;
		c.anchor = GridBagConstraints.CENTER;

		JLabel title = new JLabel(side == Side.LEFT ? "Left module" : "Right module");
		title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 2f));
		p.add(title, c);

		JLabel port = new JLabel(" ");
		portLabels.put(side, port);
		c.insets = new Insets(0, 0, 8, 0);
		p.add(port, c);

		MatrixPreview preview = new MatrixPreview();
		previews.put(side, preview);
		c.insets = new Insets(0, 0, 10, 0);
		p.add(preview, c);

		// Two pickers: the group (System monitoring, OSRS, Animations, Other), then what in it.
		JComboBox<Source.Category> category = new JComboBox<>(Source.Category.values());
		category.setSelectedItem(settings.source(side).category());
		JComboBox<Object> picker = new JComboBox<>();
		// Show every choice without scrolling, so the longest group fits.
		picker.setMaximumRowCount(Source.Category.SYSTEM.sources().size());
		boolean[] filling = {false};
		Runnable fillPicker = () ->
		{
			filling[0] = true;
			picker.removeAllItems();
			Source.Category chosen = (Source.Category) category.getSelectedItem();
			if (chosen == Source.Category.ANIMATIONS)
			{
				for (Object a : animationItems())
				{
					picker.addItem(a);
				}
				Object current = itemForKey(settings.animationKey(side));
				picker.setSelectedItem(current != null ? current : picker.getItemAt(0));
			}
			else
			{
				for (Source s : chosen.sources())
				{
					picker.addItem(s);
				}
				Source current = settings.source(side);
				picker.setSelectedItem(current.category() == chosen ? current : picker.getItemAt(0));
			}
			filling[0] = false;
		};
		fillPicker.run();
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(0, 2, 1, 0);
		p.add(caption("Group"), c);
		c.insets = new Insets(0, 0, 6, 0);
		p.add(category, c);
		c.insets = new Insets(0, 2, 1, 0);
		p.add(caption("Shows"), c);
		c.insets = new Insets(0, 0, 6, 0);
		p.add(picker, c);

		JComboBox<Object> style = GroupedCombo.of(GroupedCombo.styleGroups(), settings.style(side), Style.class,
			chosen -> settings.setStyle(side, chosen));
		style.setToolTipText("How the reading is drawn");
		stylePickers.put(side, style);

		// Beside "Auto: rotate readings": how long each reading shows (the same for both sides).
		javax.swing.JSpinner autoSeconds = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.autoSeconds(), 3, 120, 1));
		autoSeconds.setToolTipText("How long each reading shows before the next");
		autoSeconds.addChangeListener(e -> settings.setAutoSeconds((Integer) autoSeconds.getValue()));
		autoSpinners.put(side, autoSeconds);
		JPanel autoRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		autoRow.add(new JLabel("Rotate every"));
		autoRow.add(autoSeconds);
		autoRow.add(new JLabel("seconds"));

		// Under the style: an icon at the top of the bar, and a line at the recent peak.
		javax.swing.JCheckBox icon = new javax.swing.JCheckBox("Icon", settings.icon(side));
		icon.setToolTipText("Show the reading's icon at the top of the module, so you can tell what the bar is without the window");
		icon.addActionListener(e -> settings.setIcon(side, icon.isSelected()));
		javax.swing.JCheckBox peakLine = new javax.swing.JCheckBox("Peak line", settings.peakLine(side));
		peakLine.setToolTipText("A dim line at the highest value of the last 30 seconds (the waterfall already shows its history)");
		peakLine.addActionListener(e -> settings.setPeakLine(side, peakLine.isSelected()));
		JPanel styleCard = new JPanel(new BorderLayout(0, 2));
		styleCard.add(style, BorderLayout.NORTH);
		JPanel extras = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
		extras.add(icon);
		extras.add(Box.createHorizontalStrut(12));
		extras.add(peakLine);
		JPanel under = new JPanel(new BorderLayout(0, 2));
		under.add(autoRow, BorderLayout.NORTH);
		under.add(extras, BorderLayout.SOUTH);
		styleCard.add(under, BorderLayout.SOUTH);

		// Compact view: one picker per bar, side by side.
		JPanel compactRow = new JPanel(new java.awt.GridLayout(1, 2, 6, 0));
		for (int slot = 0; slot < 2; slot++)
		{
			int s = slot;
			JComboBox<Metric> bar = new JComboBox<>(Metric.values());
			bar.setSelectedItem(settings.compact(side, s));
			bar.setToolTipText(s == 0 ? "Left bar" : "Right bar");
			bar.addActionListener(e -> settings.setCompact(side, s, (Metric) bar.getSelectedItem()));
			compactRow.add(bar);
		}

		// Clock: its look, and, for the sun clocks, where the app thinks you are.
		JLabel clockPlace = placeNote(side);
		JComboBox<Object> clockStyle = GroupedCombo.of(GroupedCombo.clockGroups(), settings.clockStyle(side),
			ClockStyle.class, chosen ->
			{
				settings.setClockStyle(side, chosen);
				clockPlace.setVisible(chosen.usesSun());
			});
		clockStyle.setToolTipText("How the clock looks");
		clockPlace.setVisible(settings.clockStyle(side).usesSun());
		JPanel clockCard = new JPanel(new BorderLayout(0, 2));
		clockCard.add(clockStyle, BorderLayout.NORTH);
		clockCard.add(clockPlace, BorderLayout.SOUTH);

		// Weather: its look, where the app thinks you are, and the credit Open-Meteo asks for.
		JComboBox<WeatherStyle> weatherStyle = new JComboBox<>(WeatherStyle.values());
		weatherStyle.setSelectedItem(settings.weatherStyle(side));
		weatherStyle.setToolTipText("How the weather looks");
		weatherStyle.addActionListener(e -> settings.setWeatherStyle(side, (WeatherStyle) weatherStyle.getSelectedItem()));
		JPanel weatherCard = new JPanel(new BorderLayout(0, 2));
		weatherCard.add(weatherStyle, BorderLayout.NORTH);
		weatherCard.add(placeNote(side), BorderLayout.CENTER);
		weatherCard.add(creditLink(), BorderLayout.SOUTH);

		JComboBox<DateStyle> dateStyle = new JComboBox<>(DateStyle.values());
		dateStyle.setSelectedItem(settings.dateStyle(side));
		dateStyle.setToolTipText("How the date looks");
		dateStyle.addActionListener(e -> settings.setDateStyle(side, (DateStyle) dateStyle.getSelectedItem()));
		JPanel dateCard = new JPanel(new BorderLayout());
		dateCard.add(dateStyle, BorderLayout.NORTH);

		// The row under "Shows" holds the style picker or the compact pickers.
		java.awt.CardLayout cards = new java.awt.CardLayout();
		JPanel options = new JPanel(cards);
		options.add(styleCard, "style");
		JPanel compactCard = new JPanel(new BorderLayout());
		compactCard.add(compactRow, BorderLayout.NORTH);
		options.add(compactCard, "compact");
		options.add(clockCard, "clock");
		options.add(dateCard, "date");
		options.add(weatherCard, "weather");
		options.add(new JPanel(), "none");
		JLabel lookCaption = caption("Look");
		c.insets = new Insets(0, 2, 1, 0);
		p.add(lookCaption, c);
		c.insets = new Insets(0, 0, 4, 0);
		p.add(options, c);

		Runnable showOptions = () ->
		{
			Source chosen = settings.source(side);
			cards.show(options, chosen == Source.COMPACT ? "compact"
				: chosen == Source.ANIMATION ? "none"
				: chosen == Source.CLOCK ? "clock"
				: chosen == Source.DATE ? "date"
				: chosen == Source.WEATHER ? "weather"
				: "style");
			boolean auto = chosen == Source.AUTO_ROTATE || chosen == Source.AUTO_UNUSUAL;
			lookCaption.setText(chosen == Source.COMPACT ? "Readings" : "Look");
			lookCaption.setVisible(chosen != Source.ANIMATION && chosen != Source.APPS && chosen != Source.OFF);
			autoRow.setVisible(chosen == Source.AUTO_ROTATE);
			style.setEnabled(chosen.metric() != null || chosen == Source.GPU_SPLIT || auto);
			// Auto mode always shows the icon, since the reading changes under you.
			icon.setEnabled(chosen.metric() != null);
			peakLine.setEnabled((chosen.metric() != null || auto) && settings.style(side) != Style.WATERFALL);
		};
		style.addActionListener(e -> showOptions.run());
		Runnable apply = () ->
		{
			Object item = picker.getSelectedItem();
			if (filling[0] || item == null)
			{
				return;
			}
			if (item instanceof Animation || item instanceof Drawn)
			{
				settings.setAnimationKey(side, keyForItem(item));
				settings.setSource(side, Source.ANIMATION);
			}
			else
			{
				settings.setSource(side, (Source) item);
			}
			showOptions.run();
		};
		picker.addActionListener(e -> apply.run());
		// A new group shows its first choice (or what this side already shows from it) straight away.
		category.addActionListener(e ->
		{
			fillPicker.run();
			apply.run();
		});
		// A drawn animation saved or deleted shows up in the menu straight away.
		library.addListener(() -> javax.swing.SwingUtilities.invokeLater(() ->
		{
			if (category.getSelectedItem() == Source.Category.ANIMATIONS)
			{
				fillPicker.run();
				// If this side's drawn animation was deleted, switch to what the menu now shows.
				if (library.resolve(settings.animationKey(side)) == null)
				{
					apply.run();
				}
			}
		}));
		showOptions.run();

		JLabel reading = new JLabel(" ");
		reading.setFont(reading.getFont().deriveFont(reading.getFont().getSize2D() - 1f));
		// Room for two lines, so a long line wraps instead of being cut off, and the layout doesn't jump.
		int lineHeight = reading.getFontMetrics(reading.getFont()).getHeight();
		reading.setPreferredSize(new java.awt.Dimension(240, lineHeight * 2 + 4));
		reading.setVerticalAlignment(SwingConstants.TOP);
		reading.setHorizontalAlignment(SwingConstants.CENTER);
		readingLabels.put(side, reading);
		c.insets = new Insets(0, 0, 0, 0);
		p.add(reading, c);
		return p;
	}

	/** The alarm's on box, kept in step when a "Once" alarm turns itself off. */
	private final java.util.List<javax.swing.JCheckBox> alarmOnBoxes = new java.util.ArrayList<>();

	/** A menu of the alarm sounds, the basic ones first, then those that match an ending. */
	private static JComboBox<AlarmSound> soundPicker(AlarmSound selected, java.util.function.Consumer<AlarmSound> onPick)
	{
		JComboBox<AlarmSound> box = new JComboBox<>(AlarmSound.values());
		box.setMaximumRowCount(AlarmSound.values().length);
		box.setSelectedItem(selected);
		box.addActionListener(e -> onPick.accept((AlarmSound) box.getSelectedItem()));
		return box;
	}

	/** Plays the chosen sound once, so you can hear it before it's needed. */
	private JButton playButton(JComboBox<AlarmSound> picker, java.util.function.Supplier<TimerEnding> ending)
	{
		JButton play = new JButton("\u25B6");
		play.setToolTipText("Play this sound once");
		play.addActionListener(e -> compositor.previewSound((AlarmSound) picker.getSelectedItem(), ending.get()));
		return play;
	}

	/** A small grey caption over a menu, such as "Group". */
	private static JLabel caption(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(l.getFont().deriveFont(l.getFont().getSize2D() - 1f));
		l.setEnabled(false);
		l.setHorizontalAlignment(SwingConstants.LEFT);
		return l;
	}

	/** A line under a clock or weather look saying where the app thinks you are; refreshed with the window. */
	private JLabel placeNote(Side side)
	{
		JLabel l = caption(placeText());
		placeNotes.computeIfAbsent(side, k -> new java.util.ArrayList<>()).add(l);
		return l;
	}

	private String placeText()
	{
		double lat = settings.latitude();
		double lon = settings.longitude();
		if (!Double.isFinite(lat) || !Double.isFinite(lon))
		{
			return "Location not set: Time and weather tab";
		}
		String name = settings.placeName();
		return "Location: " + (name.isEmpty() ? String.format(java.util.Locale.ROOT, "%.2f, %.2f", lat, lon) : name);
	}

	/** Text for the line under a module, wrapped so a long line isn't cut off. */
	private static String wrap(String text)
	{
		if (text == null || text.isBlank())
		{
			return " ";
		}
		String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		return "<html><div style='text-align:center;width:200px'>" + safe + "</div></html>";
	}

	/** "Weather data by Open-Meteo.com", opening their site, as their licence asks. */
	private JLabel creditLink()
	{
		return link("Weather data by Open-Meteo.com", "https://open-meteo.com/", "https://open-meteo.com/ (CC BY 4.0)");
	}

	/** Makes the map's tile source from the tile address; tests and screenshots swap in their own. */
	static java.util.function.Function<String, MapPicker.TileSource> tileSources = TileStore::new;

	/** A line of text that opens a web page when clicked. */
	private static JLabel link(String text, String url, String tip)
	{
		JLabel credit = new JLabel("<html><a href=''>" + text + "</a></html>");
		credit.setToolTipText(tip);
		credit.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		credit.addMouseListener(new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e)
			{
				try
				{
					if (java.awt.Desktop.isDesktopSupported())
					{
						java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
					}
				}
				catch (Exception ignored)
				{
					// No browser to open: the tooltip still shows the address.
				}
			}
		});
		return credit;
	}

	/**
	 * Where you are (searched by town, or typed as numbers), degrees C or F, and
	 * how the forecast and today's sunrise and sunset stand. Used by the weather
	 * and the two sun clocks.
	 */
	private JPanel timeControls()
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.insets = new Insets(0, 0, 6, 8);
		c.anchor = GridBagConstraints.WEST;

		// Search by town: only the typed name goes to Open-Meteo, and only on Search.
		javax.swing.JTextField town = new javax.swing.JTextField(14);
		town.setToolTipText("A town or city, such as Lyon. Press Search, then pick the right one.");
		JButton search = new JButton("Search");
		JComboBox<Geocoder.Place> found = new JComboBox<>();
		found.setVisible(false);
		JLabel searchNote = caption(" ");
		Runnable doSearch = () ->
		{
			String name = town.getText().trim();
			if (name.length() < 2)
			{
				searchNote.setText("Type at least two letters of a town");
				return;
			}
			search.setEnabled(false);
			searchNote.setText("Searching\u2026");
			new Thread(() ->
			{
				String note;
				java.util.List<Geocoder.Place> places = java.util.List.of();
				try
				{
					places = Geocoder.search(name);
					note = places.isEmpty() ? "No town by that name" : "Pick yours from the list";
				}
				catch (Exception ex)
				{
					note = "Couldn't reach Open-Meteo's search (" + ex.getMessage() + ")";
				}
				java.util.List<Geocoder.Place> result = places;
				String text = note;
				javax.swing.SwingUtilities.invokeLater(() ->
				{
					found.removeAllItems();
					for (Geocoder.Place place : result)
					{
						found.addItem(place);
					}
					found.setSelectedIndex(-1);
					found.setVisible(!result.isEmpty());
					searchNote.setText(text);
					search.setEnabled(true);
					p.revalidate();
				});
			}, "town-search").start();
		};
		search.addActionListener(e -> doSearch.run());
		town.addActionListener(e -> doSearch.run());
		found.addActionListener(e ->
		{
			Geocoder.Place place = (Geocoder.Place) found.getSelectedItem();
			if (place != null)
			{
				settings.setLocation(place.latitude(), place.longitude(), place.label());
				searchNote.setText("Location set to " + place.label());
			}
		});
		JPanel searchRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		searchRow.add(town);
		searchRow.add(search);
		searchRow.add(found);
		addRow(p, c, new JLabel("Find your town"), searchRow);
		addRow(p, c, new JLabel(" "), searchNote);

		// Or type the numbers.
		javax.swing.JTextField lat = new javax.swing.JTextField(7);
		javax.swing.JTextField lon = new javax.swing.JTextField(7);
		lat.setToolTipText("Latitude, such as 51.5 (north positive)");
		lon.setToolTipText("Longitude, such as -0.1 (east positive)");
		Runnable show = () ->
		{
			lat.setText(Double.isFinite(settings.latitude()) ? Double.toString(settings.latitude()) : "");
			lon.setText(Double.isFinite(settings.longitude()) ? Double.toString(settings.longitude()) : "");
		};
		Runnable commit = () ->
		{
			double a = Settings.coordinate(lat.getText(), 90);
			double b = Settings.coordinate(lon.getText(), 180);
			boolean same = Double.compare(a, settings.latitude()) == 0 && Double.compare(b, settings.longitude()) == 0;
			if (!same)
			{
				settings.setLocation(a, b);
			}
			show.run();
		};
		lat.addActionListener(e -> commit.run());
		lon.addActionListener(e -> commit.run());
		java.awt.event.FocusAdapter onLeave = new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				commit.run();
			}
		};
		lat.addFocusListener(onLeave);
		lon.addFocusListener(onLeave);
		// A search fills the numbers in too.
		found.addActionListener(e -> show.run());
		show.run();
		JButton forget = new JButton("Forget");
		forget.setToolTipText("Clear the location; the sun clocks then guess from your time zone and the weather stops");
		forget.addActionListener(e ->
		{
			settings.setLocation(Double.NaN, Double.NaN);
			show.run();
			searchNote.setText("Location cleared");
		});
		JPanel numbers = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		numbers.add(new JLabel("Latitude"));
		numbers.add(lat);
		numbers.add(new JLabel("Longitude"));
		numbers.add(lon);
		numbers.add(forget);

		// Or pick it on a map, in a window of its own so this one doesn't grow. Nothing is
		// asked of OpenStreetMap until that window opens.
		JButton onMap = new JButton("Pick on a map\u2026");
		onMap.setToolTipText("See the location on a map and click to move it. The map comes from OpenStreetMap, which sees the area you look at.");
		javax.swing.JDialog[] mapWindow = new javax.swing.JDialog[1];
		MapPicker[] map = new MapPicker[1];
		JLabel mapPlace = caption(" ");
		Runnable mapPlaceText = () -> mapPlace.setText(placeText());
		Runnable mapSync = () ->
		{
			mapPlaceText.run();
			// Only when the place changed, so leaving a box untouched doesn't pull the map back.
			if (map[0] != null && (Double.compare(map[0].markerLat(), settings.latitude()) != 0
				|| Double.compare(map[0].markerLon(), settings.longitude()) != 0))
			{
				map[0].setMarker(settings.latitude(), settings.longitude(), true);
			}
		};
		onMap.addActionListener(e ->
		{
			if (mapWindow[0] == null)
			{
				MapPicker picker = new MapPicker(tileSources.apply(settings.mapTiles()));
				picker.setPreferredSize(new java.awt.Dimension(560, 380));
				picker.onPick(ll ->
				{
					settings.setLocation(ll[0], ll[1]);
					show.run();
					found.setSelectedIndex(-1);
					mapPlaceText.run();
					searchNote.setText(String.format(java.util.Locale.ROOT, "Location set from the map: %.4f, %.4f", ll[0], ll[1]));
				});
				JButton in = new JButton("+");
				JButton out = new JButton("\u2212");
				in.setToolTipText("Zoom in");
				out.setToolTipText("Zoom out");
				in.addActionListener(ev -> picker.zoomBy(1));
				out.addActionListener(ev -> picker.zoomBy(-1));
				JButton close = new JButton("Close");
				JPanel bottom = new JPanel(new BorderLayout(8, 0));
				JPanel zoomRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
				zoomRow.add(in);
				zoomRow.add(out);
				JPanel right = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
				right.add(link("Report a map problem", "https://www.openstreetmap.org/fixthemap",
					"Tell OpenStreetMap about something wrong on the map"));
				right.add(close);
				bottom.add(zoomRow, BorderLayout.WEST);
				bottom.add(right, BorderLayout.EAST);
				JPanel content = new JPanel(new BorderLayout(0, 6));
				content.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
				JPanel top = new JPanel(new java.awt.GridLayout(2, 1, 0, 2));
				top.add(mapPlace);
				top.add(caption("Click the map to put your location there. Drag to move it, scroll to zoom."));
				content.add(top, BorderLayout.NORTH);
				content.add(picker, BorderLayout.CENTER);
				content.add(bottom, BorderLayout.SOUTH);
				javax.swing.JDialog dialog = new javax.swing.JDialog(this, "Location on the map", false);
				dialog.setContentPane(content);
				dialog.pack();
				dialog.setLocationRelativeTo(this);
				close.addActionListener(ev -> dialog.setVisible(false));
				map[0] = picker;
				mapWindow[0] = dialog;
				if (Double.isFinite(settings.latitude()) && Double.isFinite(settings.longitude()))
				{
					picker.setMarker(settings.latitude(), settings.longitude(), true);
				}
				else
				{
					// No place yet: start on the part of the world the time zone points to.
					double guessLon = java.util.TimeZone.getDefault().getRawOffset() / 3_600_000.0 * 15.0;
					picker.centerOn(35, guessLon, 3);
				}
			}
			mapPlaceText.run();
			mapWindow[0].setVisible(true);
			map[0].requestFocusInWindow();
		});
		found.addActionListener(e -> mapSync.run());
		lat.addActionListener(e -> mapSync.run());
		lon.addActionListener(e -> mapSync.run());
		java.awt.event.FocusAdapter mapOnLeave = new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				mapSync.run();
			}
		};
		lat.addFocusListener(mapOnLeave);
		lon.addFocusListener(mapOnLeave);
		forget.addActionListener(e -> mapSync.run());
		numbers.add(onMap);
		addRow(p, c, new JLabel("Or type it"), numbers);

		JComboBox<String> unit = new JComboBox<>(new String[] {"\u00B0C", "\u00B0F"});
		unit.setSelectedIndex(settings.fahrenheit() ? 1 : 0);
		unit.setToolTipText("Degrees Celsius or Fahrenheit");
		unit.addActionListener(e -> settings.setFahrenheit(unit.getSelectedIndex() == 1));
		JPanel unitRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
		unitRow.add(unit);
		addRow(p, c, new JLabel("Units"), unitRow);

		weatherStatusLabel.setFont(weatherStatusLabel.getFont().deriveFont(weatherStatusLabel.getFont().getSize2D() - 1f));
		addRow(p, c, new JLabel("Weather"), weatherStatusLabel);
		addRow(p, c, new JLabel(" "), creditLink());
		sunStatusLabel.setFont(sunStatusLabel.getFont().deriveFont(sunStatusLabel.getFont().getSize2D() - 1f));
		addRow(p, c, new JLabel("Sun"), sunStatusLabel);
		return p;
	}

	private JPanel controls()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));

		tabs.addTab("Display", padded(displayControls()));
		tabs.addTab("Time and weather", padded(timeControls()));
		tabs.addTab("OSRS", padded(osrsControls()));
		tabs.addTab("Animations", padded(animationControls()));
		tabs.addTab("Timer and alarm", padded(timerControls()));
		tabs.setAlignmentX(CENTER_ALIGNMENT);
		p.add(tabs);
		p.add(Box.createVerticalStrut(8));

		JPanel buttons = new JPanel(new BorderLayout());
		JPanel leftButtons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		JButton identify = new JButton("Identify");
		identify.setToolTipText("Show L and R on the modules for a few seconds");
		identify.addActionListener(e -> compositor.identify());
		JButton swap = new JButton("Swap sides");
		swap.setToolTipText("Use this if the left image shows on the right module");
		swap.addActionListener(e -> displays.swapSides());
		JButton quitButton = new JButton("Quit");
		quitButton.setToolTipText("Turn the displays off and stop the app");
		quitButton.addActionListener(e -> quit.run());
		leftButtons.add(identify);
		leftButtons.add(swap);
		buttons.add(leftButtons, BorderLayout.WEST);
		// Quit sits apart from the others, so it isn't pressed by mistake.
		buttons.add(quitButton, BorderLayout.EAST);
		buttons.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, buttons.getPreferredSize().height));
		p.add(buttons);

		appStatus.setHorizontalAlignment(SwingConstants.CENTER);
		appStatus.setAlignmentX(CENTER_ALIGNMENT);
		p.add(appStatus);
		JLabel hint = new JLabel("Closing this window keeps the displays running. Open the app again to bring it back.");
		hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1f));
		hint.setEnabled(false);
		hint.setAlignmentX(CENTER_ALIGNMENT);
		p.add(Box.createVerticalStrut(4));
		p.add(hint);
		return p;
	}

	private static JPanel padded(JPanel inner)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		p.add(inner, BorderLayout.NORTH);
		return p;
	}

	/**
	 * Brightness sets the brightest pixel; Contrast pushes the dim ones darker
	 * without changing the brightest. Then the battery saver and room light.
	 */
	private JPanel displayControls()
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.insets = new Insets(0, 0, 6, 8);
		c.anchor = GridBagConstraints.WEST;

		JSlider brightness = new JSlider(1, 100, settings.brightness());
		brightness.setToolTipText("How bright the brightest pixels are");
		brightness.addChangeListener(e ->
		{
			settings.setSavingPaused(brightness.getValueIsAdjusting());
			settings.setBrightness(brightness.getValue());
			updateSliderLabels();
		});
		addRow(p, c, brightnessLabel, brightness);

		JSlider contrast = new JSlider(0, 100, settings.contrast());
		contrast.setToolTipText("Higher makes dim pixels darker, so they stand apart from bright ones. 0 is the original look.");
		contrast.addChangeListener(e ->
		{
			settings.setSavingPaused(contrast.getValueIsAdjusting());
			settings.setContrast(contrast.getValue());
			updateSliderLabels();
		});
		addRow(p, c, contrastLabel, contrast);
		updateSliderLabels();

		addRow(p, c, new JLabel("Battery saver"), batteryControls());

		javax.swing.JCheckBox light = new javax.swing.JCheckBox("Follow room light", settings.followLight());
		light.setToolTipText("Dim the modules in a dark room, using the light sensor above the screen. Brightness stays the most they get.");
		light.addActionListener(e -> settings.setFollowLight(light.isSelected()));
		JPanel lightRow = new JPanel(new BorderLayout(8, 0));
		lightRow.add(light, BorderLayout.WEST);
		lightLabel.setFont(lightLabel.getFont().deriveFont(lightLabel.getFont().getSize2D() - 1f));
		lightRow.add(lightLabel, BorderLayout.CENTER);
		addRow(p, c, new JLabel("Light"), lightRow);

		return p;
	}

	/** RuneLite: where the plugin's readings come from, the XP drop pop-up and the low Hitpoints or Prayer warning. */
	private JPanel osrsControls()
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.insets = new Insets(0, 0, 6, 8);
		c.anchor = GridBagConstraints.WEST;
		// RuneLite readings come from the ESP32 XP Tracker plugin's local web server.
		javax.swing.JSpinner port = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.gamePort(), 1, 65535, 1));
		port.setEditor(new javax.swing.JSpinner.NumberEditor(port, "#"));
		port.setToolTipText("The \"Server Port\" setting of the ESP32 XP Tracker plugin in RuneLite (8080 unless you changed it)");
		port.addChangeListener(e -> settings.setGamePort((Integer) port.getValue()));
		JPanel portRow = new JPanel(new BorderLayout(8, 0));
		portRow.add(port, BorderLayout.WEST);
		gameLabel.setFont(gameLabel.getFont().deriveFont(gameLabel.getFont().getSize2D() - 1f));
		portRow.add(gameLabel, BorderLayout.CENTER);
		addRow(p, c, new JLabel("RuneLite port"), portRow);

		javax.swing.JCheckBox drops = new javax.swing.JCheckBox("XP drops", settings.xpDrops());
		drops.setToolTipText("When XP comes in, flash and show the amount rising on the side that shows a RuneLite reading (the right side if neither does)");
		drops.addActionListener(e -> settings.setXpDrops(drops.isSelected()));
		javax.swing.JSpinner warn = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.warnPercent(), 0, 90, 5));
		warn.setToolTipText("Pulse the edge of both modules while Hitpoints or Prayer is below this percent. 0 turns it off.");
		warn.addChangeListener(e -> settings.setWarnPercent((Integer) warn.getValue()));
		JPanel extras = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		extras.add(drops);
		extras.add(Box.createHorizontalStrut(8));
		extras.add(new JLabel("Warn below"));
		extras.add(warn);
		extras.add(new JLabel("% HP or Prayer"));
		addRow(p, c, new JLabel("RuneLite"), extras);
		return p;
	}

	/** What plays on the lock screen, and how fast every animation runs. */
	private JPanel animationControls()
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.insets = new Insets(0, 0, 6, 8);
		c.anchor = GridBagConstraints.WEST;

		JComboBox<LockAction> lock = new JComboBox<>(LockAction.values());
		lock.setSelectedItem(settings.lockAction());
		lock.setToolTipText("What the modules do while the screen is locked: stay as they are, turn off, or play an animation, dimmed so a dark room stays dark");
		JComboBox<Object> lockAnimation = new JComboBox<>();
		lockAnimation.setMaximumRowCount(Animation.values().length);
		lockAnimation.setToolTipText("The animation the lock screen plays");
		boolean[] filling = {false};
		Runnable fillLock = () ->
		{
			filling[0] = true;
			lockAnimation.removeAllItems();
			for (Object a : animationItems())
			{
				lockAnimation.addItem(a);
			}
			Object current = itemForKey(settings.lockAnimationKey());
			lockAnimation.setSelectedItem(current != null ? current : Animation.BREATHING);
			filling[0] = false;
		};
		fillLock.run();
		lockAnimation.setEnabled(settings.lockAction().animates());
		lockAnimation.addActionListener(e ->
		{
			if (!filling[0] && lockAnimation.getSelectedItem() != null)
			{
				settings.setLockAnimationKey(keyForItem(lockAnimation.getSelectedItem()));
			}
		});
		library.addListener(() -> javax.swing.SwingUtilities.invokeLater(fillLock));
		lock.addActionListener(e ->
		{
			settings.setLockAction((LockAction) lock.getSelectedItem());
			lockAnimation.setEnabled(settings.lockAction().animates());
		});
		JPanel lockRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		lockRow.add(lock);
		lockRow.add(lockAnimation);
		addRow(p, c, new JLabel("Screen locked"), lockRow);

		JLabel speedLabel = new JLabel();
		JSlider speed = new JSlider(Settings.MIN_ANIMATION_SPEED, Settings.MAX_ANIMATION_SPEED, settings.animationSpeed());
		speed.setToolTipText("How fast every animation plays, on a side or on the lock screen. 100 % is normal.");
		Runnable speedText = () -> speedLabel.setText("Speed  " + speed.getValue() + " %");
		speed.addChangeListener(e ->
		{
			settings.setSavingPaused(speed.getValueIsAdjusting());
			settings.setAnimationSpeed(speed.getValue());
			speedText.run();
		});
		speedText.run();
		speedLabel.setPreferredSize(new java.awt.Dimension(110, speedLabel.getPreferredSize().height));
		addRow(p, c, speedLabel, speed);

		// The animation maker: draw your own, then pick it like any other.
		JComboBox<Drawn> mine = new JComboBox<>();
		mine.setToolTipText("Animations you drew");
		JButton edit = new JButton("Edit");
		JButton delete = new JButton("Delete");
		Runnable fillMine = () ->
		{
			Object was = mine.getSelectedItem();
			mine.removeAllItems();
			for (CustomAnimation a : library.list())
			{
				mine.addItem(new Drawn(a));
			}
			if (was != null)
			{
				mine.setSelectedItem(was);
			}
			boolean any = mine.getItemCount() > 0;
			mine.setEnabled(any);
			edit.setEnabled(any);
			delete.setEnabled(any);
		};
		fillMine.run();
		library.addListener(() -> javax.swing.SwingUtilities.invokeLater(fillMine));
		JButton make = new JButton("New animation\u2026");
		make.setToolTipText("Draw your own animation, frame by frame");
		make.addActionListener(e -> new AnimationEditor(this, library, null).setVisible(true));
		edit.addActionListener(e ->
		{
			Drawn d = (Drawn) mine.getSelectedItem();
			if (d != null)
			{
				new AnimationEditor(this, library, library.get(d.animation.name())).setVisible(true);
			}
		});
		delete.addActionListener(e ->
		{
			Drawn d = (Drawn) mine.getSelectedItem();
			if (d == null || javax.swing.JOptionPane.showConfirmDialog(this,
				"Delete \u201C" + d.animation.name() + "\u201D? This can't be undone.", "Delete animation",
				javax.swing.JOptionPane.OK_CANCEL_OPTION) != javax.swing.JOptionPane.OK_OPTION)
			{
				return;
			}
			try
			{
				library.delete(d.animation.name());
			}
			catch (java.io.IOException ex)
			{
				javax.swing.JOptionPane.showMessageDialog(this, "Couldn't delete it: " + ex.getMessage());
			}
		});
		JPanel mineRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		mineRow.add(make);
		mineRow.add(mine);
		mineRow.add(edit);
		mineRow.add(delete);
		addRow(p, c, new JLabel("Your animations"), mineRow);

		JLabel hint = new JLabel("To show an animation on a module, pick Animations above that module.");
		hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1f));
		hint.setEnabled(false);
		c.gridx = 0;
		c.gridwidth = 2;
		p.add(hint, c);
		c.gridwidth = 1;
		return p;
	}

	/** The built-in animations, then the ones the user drew. */
	private java.util.List<Object> animationItems()
	{
		java.util.List<Object> items = new java.util.ArrayList<>(java.util.Arrays.asList(Animation.values()));
		for (CustomAnimation a : library.list())
		{
			items.add(new Drawn(a));
		}
		return items;
	}

	/** The menu item for a saved animation key, or null if it names a drawn one that was deleted. */
	private Object itemForKey(String key)
	{
		Playable p = library.resolve(key);
		return p instanceof CustomAnimation ? new Drawn((CustomAnimation) p) : p;
	}

	private static String keyForItem(Object item)
	{
		return item instanceof Drawn ? AnimationLibrary.keyFor(((Drawn) item).animation) : Settings.key((Animation) item);
	}

	private static void addRow(JPanel p, GridBagConstraints c, java.awt.Component label, java.awt.Component field)
	{
		c.gridx = 0;
		c.weightx = 0;
		c.fill = GridBagConstraints.NONE;
		p.add(label, c);
		c.gridx = 1;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		p.add(field, c);
		c.gridy++;
	}

	/** On battery at or below a charge: keep as is, dim to half, or turn the modules off. */
	private JPanel batteryControls()
	{
		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		row.add(new JLabel("At or below"));
		javax.swing.JSpinner level = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.batteryLevel(), 5, 100, 5));
		level.setToolTipText("Battery charge in percent");
		level.addChangeListener(e -> settings.setBatteryLevel((Integer) level.getValue()));
		row.add(level);
		row.add(new JLabel("%"));
		JComboBox<BatterySaver> saver = new JComboBox<>(BatterySaver.values());
		saver.setSelectedItem(settings.batterySaver());
		saver.setToolTipText("What the modules do once the battery is this low and the charger is unplugged. A running timer still shows.");
		saver.addActionListener(e -> settings.setBatterySaver((BatterySaver) saver.getSelectedItem()));
		row.add(saver);
		return row;
	}

	/**
	 * The countdown timer: a length in minutes with three quick picks, start, pause
	 * and cancel, how it ends, and whether the right module shows the time left.
	 */
	private JPanel timerControls()
	{
		CountdownTimer timer = compositor.countdown();
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));

		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		row.add(new JLabel("Length"));
		javax.swing.JSpinner minutes = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.timerMinutes(), 1, 99, 1));
		minutes.setToolTipText("Minutes");
		minutes.addChangeListener(e -> settings.setTimerMinutes((Integer) minutes.getValue()));
		row.add(minutes);
		row.add(new JLabel("min"));
		for (int preset : new int[]{5, 15, 25})
		{
			JButton b = new JButton(preset + " min");
			b.setToolTipText("Start a " + preset + " minute timer");
			b.addActionListener(e ->
			{
				minutes.setValue(preset);
				timer.start(preset * 60L);
			});
			row.add(b);
		}
		JButton start = new JButton("Start");
		start.setToolTipText("Start the timer, or start it again from the top");
		start.addActionListener(e -> timer.start(((Integer) minutes.getValue()) * 60L));
		row.add(start);
		timerPause.addActionListener(e -> timer.togglePause());
		row.add(timerPause);
		timerCancel.setToolTipText("Stop the timer, or dismiss it once it has ended");
		timerCancel.addActionListener(e -> timer.cancel());
		row.add(timerCancel);
		p.add(row);

		JPanel options = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		options.add(new JLabel("Countdown"));
		JComboBox<TimerStyle> style = new JComboBox<>(TimerStyle.values());
		style.setSelectedItem(settings.timerStyle());
		style.setToolTipText("What drains from the top while the timer runs");
		style.addActionListener(e -> settings.setTimerStyle((TimerStyle) style.getSelectedItem()));
		options.add(style);
		options.add(new JLabel("Ending"));
		JComboBox<TimerEnding> ending = new JComboBox<>(TimerEnding.values());
		ending.setSelectedItem(settings.timerEnding());
		ending.setToolTipText("The calm animation when the timer reaches zero");
		ending.addActionListener(e -> settings.setTimerEnding((TimerEnding) ending.getSelectedItem()));
		options.add(ending);
		javax.swing.JCheckBox digits = new javax.swing.JCheckBox("Time left on the right module",
			settings.timerDigits());
		digits.setToolTipText("Off: both modules drain together");
		digits.addActionListener(e -> settings.setTimerDigits(digits.isSelected()));
		options.add(digits);
		p.add(Box.createVerticalStrut(6));
		p.add(options);
		JPanel timerSoundRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		timerSoundRow.add(new JLabel("Sound"));
		JComboBox<AlarmSound> timerSound = soundPicker(settings.timerSound(), settings::setTimerSound);
		timerSound.setToolTipText("What plays while the ending plays");
		timerSoundRow.add(timerSound);
		timerSoundRow.add(playButton(timerSound, () -> (TimerEnding) ending.getSelectedItem()));
		p.add(Box.createVerticalStrut(6));
		p.add(timerSoundRow);
		timerStatus.setFont(timerStatus.getFont().deriveFont(timerStatus.getFont().getSize2D() - 1f));
		JPanel status = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		status.add(timerStatus);
		p.add(Box.createVerticalStrut(6));
		p.add(status);

		// The clock alarm.
		p.add(Box.createVerticalStrut(8));
		javax.swing.JSeparator line = new javax.swing.JSeparator();
		line.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 2));
		p.add(line);
		p.add(Box.createVerticalStrut(8));
		AlarmClock alarm = compositor.alarm();
		JPanel alarmRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		javax.swing.JCheckBox alarmOn = new javax.swing.JCheckBox("Alarm at", settings.alarmOn());
		alarmOn.setToolTipText("Ring at this time: the ending plays on both modules with its sound until you stop it");
		alarmOn.addActionListener(e -> settings.setAlarmOn(alarmOn.isSelected()));
		alarmOnBoxes.add(alarmOn);
		java.time.LocalTime at = settings.alarmTime();
		javax.swing.JSpinner hour = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(at.getHour(), 0, 23, 1));
		javax.swing.JSpinner minute = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(at.getMinute(), 0, 59, 1));
		hour.setEditor(new javax.swing.JSpinner.NumberEditor(hour, "00"));
		minute.setEditor(new javax.swing.JSpinner.NumberEditor(minute, "00"));
		hour.setToolTipText("Hour, 0 to 23");
		minute.setToolTipText("Minute");
		javax.swing.event.ChangeListener timeChanged = e -> settings.setAlarmTime(
			java.time.LocalTime.of((Integer) hour.getValue(), (Integer) minute.getValue()));
		hour.addChangeListener(timeChanged);
		minute.addChangeListener(timeChanged);
		JComboBox<AlarmRepeat> repeat = new JComboBox<>(AlarmRepeat.values());
		repeat.setSelectedItem(settings.alarmRepeat());
		repeat.setToolTipText("On which days it rings. Once turns itself off after ringing.");
		repeat.addActionListener(e -> settings.setAlarmRepeat((AlarmRepeat) repeat.getSelectedItem()));
		alarmRow.add(alarmOn);
		alarmRow.add(hour);
		alarmRow.add(new JLabel(":"));
		alarmRow.add(minute);
		alarmRow.add(repeat);
		p.add(alarmRow);

		JPanel alarmLook = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		alarmLook.add(new JLabel("Ending"));
		JComboBox<TimerEnding> alarmEnding = new JComboBox<>(TimerEnding.values());
		alarmEnding.setSelectedItem(settings.alarmEnding());
		alarmEnding.setToolTipText("What plays on both modules while the alarm rings");
		alarmEnding.addActionListener(e -> settings.setAlarmEnding((TimerEnding) alarmEnding.getSelectedItem()));
		alarmLook.add(alarmEnding);
		alarmLook.add(new JLabel("Sound"));
		JComboBox<AlarmSound> alarmSound = soundPicker(settings.alarmSound(), settings::setAlarmSound);
		alarmSound.setToolTipText("What plays while the alarm rings");
		alarmLook.add(alarmSound);
		alarmLook.add(playButton(alarmSound, () -> (TimerEnding) alarmEnding.getSelectedItem()));
		JButton test = new JButton("Test");
		test.setToolTipText("Ring the alarm now, as it will at the set time");
		test.addActionListener(e -> alarm.ringNow());
		alarmLook.add(test);
		p.add(Box.createVerticalStrut(6));
		p.add(alarmLook);

		JPanel volumeRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		volumeRow.add(new JLabel("Volume"));
		JSlider volume = new JSlider(0, 100, settings.soundVolume());
		volume.setToolTipText("How loud the timer and alarm sounds are");
		volume.addChangeListener(e ->
		{
			settings.setSavingPaused(volume.getValueIsAdjusting());
			settings.setSoundVolume(volume.getValue());
		});
		volumeRow.add(volume);
		soundStatus.setFont(soundStatus.getFont().deriveFont(soundStatus.getFont().getSize2D() - 1f));
		volumeRow.add(soundStatus);
		p.add(Box.createVerticalStrut(6));
		p.add(volumeRow);

		JPanel alarmNow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		alarmStatus.setFont(alarmStatus.getFont().deriveFont(alarmStatus.getFont().getSize2D() - 1f));
		alarmSnooze.setToolTipText("Stop for 9 minutes, then ring again");
		alarmSnooze.addActionListener(e -> alarm.snooze());
		alarmStop.setToolTipText("Stop the alarm (or cancel a snooze)");
		alarmStop.addActionListener(e -> alarm.stop());
		alarmNow.add(alarmStatus);
		alarmNow.add(alarmSnooze);
		alarmNow.add(alarmStop);
		p.add(Box.createVerticalStrut(6));
		p.add(alarmNow);
		for (java.awt.Component part : p.getComponents())
		{
			if (part instanceof javax.swing.JComponent)
			{
				((javax.swing.JComponent) part).setAlignmentX(LEFT_ALIGNMENT);
			}
		}
		return p;
	}

	private void updateSliderLabels()
	{
		brightnessLabel.setText("Brightness " + settings.brightness() + "%");
		contrastLabel.setText("Contrast " + settings.contrast() + "%");
	}

	private void refresh()
	{
		if (!isShowing())
		{
			return;
		}
		Compositor.Snapshot snap = compositor.snapshot();
		Map<Side, String> ports = displays.ports();
		Shading shading = snap.shading();
		for (Side side : Side.values())
		{
			previews.get(side).setImage(snap.image(side), shading);
			String port = ports.get(side);
			portLabels.get(side).setText(port == null ? "Not connected" : port);
			Source source = settings.source(side);
			Metric metric = source.metric();
			String text = " ";
			if (metric != null)
			{
				text = compositor.reading(metric).text;
			}
			else if (source == Source.GPU_SPLIT)
			{
				Reading d = compositor.reading(Metric.GPU_DISCRETE);
				Reading i = compositor.reading(Metric.GPU_INTEGRATED);
				text = Metric.GPU_DISCRETE.brief(d) + "  |  " + Metric.GPU_INTEGRATED.brief(i);
			}
			else if (source == Source.MIRROR_NETWORK || source == Source.MIRROR_DISK)
			{
				Metric up = source == Source.MIRROR_NETWORK ? Metric.NETWORK_UP : Metric.DISK_WRITE;
				Metric down = source == Source.MIRROR_NETWORK ? Metric.NETWORK_DOWN : Metric.DISK_READ;
				text = compositor.reading(up).text + "  |  " + compositor.reading(down).text;
			}
			else if (source == Source.AUTO_ROTATE || source == Source.AUTO_UNUSUAL)
			{
				Metric shown = compositor.autoShowing(side);
				text = shown == null ? " " : "Auto: " + shown.brief(compositor.reading(shown));
			}
			else if (source == Source.WEATHER)
			{
				text = compositor.weatherStatus();
			}
			else if (source == Source.CLOCK && settings.clockStyle(side).usesSun())
			{
				text = compositor.sunText();
			}
			else if (source == Source.CORES)
			{
				text = compositor.coresText();
			}
			else if (source == Source.COMPACT)
			{
				Metric a = settings.compact(side, 0);
				Metric b = settings.compact(side, 1);
				text = a.brief(compositor.reading(a)) + "  |  " + b.brief(compositor.reading(b));
			}
			readingLabels.get(side).setText(wrap(text));
			for (JLabel note : placeNotes.getOrDefault(side, java.util.List.of()))
			{
				note.setText(placeText());
			}
			javax.swing.JSpinner spinner = autoSpinners.get(side);
			if (spinner != null && !spinner.getValue().equals(settings.autoSeconds()))
			{
				spinner.setValue(settings.autoSeconds());
			}
		}
		weatherStatusLabel.setText(compositor.weatherStatus());
		sunStatusLabel.setText(compositor.sunText());
		gameLabel.setText(gameStatus.get());
		lightLabel.setText(lightStatus.get());
		CountdownTimer timer = compositor.countdown();
		CountdownTimer.State state = timer.state();
		timerStatus.setText(timer.describe());
		timerPause.setText(state == CountdownTimer.State.PAUSED ? "Resume" : "Pause");
		timerPause.setEnabled(state == CountdownTimer.State.RUNNING || state == CountdownTimer.State.PAUSED);
		timerCancel.setText(state == CountdownTimer.State.ENDING || state == CountdownTimer.State.DONE ? "Dismiss" : "Cancel");
		timerCancel.setEnabled(state != CountdownTimer.State.IDLE && state != CountdownTimer.State.FADING);
		// The tab shows the time left, so a running timer is visible from the Display tab too.
		boolean counting = state == CountdownTimer.State.RUNNING || state == CountdownTimer.State.PAUSED;
		AlarmClock alarm = compositor.alarm();
		AlarmClock.State alarmState = alarm.state();
		boolean ringing = alarmState == AlarmClock.State.RINGING;
		tabs.setTitleAt(TIMER_TAB, ringing ? "Alarm ringing"
			: counting ? "Timer  " + CountdownTimer.clockText(timer.remainingMs())
			+ (state == CountdownTimer.State.PAUSED ? " (paused)" : "") : "Timer and alarm");
		if (ringing)
		{
			alarmStatus.setText("Ringing");
		}
		else if (alarmState == AlarmClock.State.SNOOZED)
		{
			alarmStatus.setText("Snoozed, rings again in " + CountdownTimer.clockText(alarm.snoozeLeftMs()));
		}
		else
		{
			alarmStatus.setText(AlarmClock.next(settings.alarmOn(), settings.alarmTime(), settings.alarmRepeat(),
				java.time.LocalDateTime.now()));
		}
		alarmSnooze.setVisible(ringing);
		alarmStop.setVisible(ringing || alarmState == AlarmClock.State.SNOOZED);
		for (javax.swing.JCheckBox box : alarmOnBoxes)
		{
			if (box.isSelected() != settings.alarmOn())
			{
				box.setSelected(settings.alarmOn());
			}
		}
		soundStatus.setText(compositor.soundStatus());
		appStatus.setText(snap.appSending ? "An app (RuneLite) is sending images." : "No app is sending images right now.");
		// Only worth saying while a side shows images from apps.
		appStatus.setVisible(settings.source(Side.LEFT) == Source.APPS || settings.source(Side.RIGHT) == Source.APPS);
	}

	/** Bring the window to the front. Call on the Swing thread. */
	void showWindow()
	{
		boolean first = !shownOnce;
		setVisible(true);
		if (first)
		{
			// Some desktops report the title bar's size only once the window is on screen.
			shownOnce = true;
			pack();
			setMinimumSize(getSize());
		}
		setExtendedState(NORMAL);
		toFront();
		requestFocus();
	}
}
