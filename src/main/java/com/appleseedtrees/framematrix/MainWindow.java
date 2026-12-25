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
 * tabs under them: Display, System monitoring, OSRS, Animations and Timer. Closing it hides it; the displays keep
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
	private final Map<Side, JComboBox<Style>> stylePickers = new EnumMap<>(Side.class);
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

		c.insets = new Insets(0, 0, 4, 0);
		p.add(new JLabel("Shows"), c);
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
		c.insets = new Insets(0, 0, 4, 0);
		c.fill = GridBagConstraints.HORIZONTAL;
		p.add(category, c);
		c.insets = new Insets(0, 0, 6, 0);
		p.add(picker, c);

		JComboBox<Style> style = new JComboBox<>(Style.values());
		style.setSelectedItem(settings.style(side));
		style.setToolTipText("How the reading is drawn");
		style.addActionListener(e -> settings.setStyle(side, (Style) style.getSelectedItem()));
		stylePickers.put(side, style);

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
		styleCard.add(extras, BorderLayout.SOUTH);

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

		// Clock: its look, and where you are when the look follows the sun.
		JComboBox<ClockStyle> clockStyle = new JComboBox<>(ClockStyle.values());
		clockStyle.setMaximumRowCount(ClockStyle.values().length);
		clockStyle.setSelectedItem(settings.clockStyle(side));
		clockStyle.setToolTipText("How the clock looks");
		JPanel where = sunPlaceRow();
		clockStyle.addActionListener(e ->
		{
			ClockStyle chosen = (ClockStyle) clockStyle.getSelectedItem();
			settings.setClockStyle(side, chosen);
			where.setVisible(chosen.usesSun());
		});
		where.setVisible(settings.clockStyle(side).usesSun());
		JPanel clockCard = new JPanel(new BorderLayout(0, 2));
		clockCard.add(clockStyle, BorderLayout.NORTH);
		clockCard.add(where, BorderLayout.SOUTH);

		// Weather: its look, degrees C or F, where you are, and the credit Open-Meteo asks for.
		JComboBox<WeatherStyle> weatherStyle = new JComboBox<>(WeatherStyle.values());
		weatherStyle.setSelectedItem(settings.weatherStyle(side));
		weatherStyle.setToolTipText("How the weather looks");
		weatherStyle.addActionListener(e -> settings.setWeatherStyle(side, (WeatherStyle) weatherStyle.getSelectedItem()));
		JComboBox<String> unit = new JComboBox<>(new String[] {"\u00B0C", "\u00B0F"});
		unit.setSelectedIndex(settings.fahrenheit() ? 1 : 0);
		unit.setToolTipText("Degrees Celsius or Fahrenheit (both sides)");
		unit.addActionListener(e ->
		{
			settings.setFahrenheit(unit.getSelectedIndex() == 1);
			for (JComboBox<String> other : unitPickers)
			{
				if (other != unit && other.getSelectedIndex() != unit.getSelectedIndex())
				{
					other.setSelectedIndex(unit.getSelectedIndex());
				}
			}
		});
		unitPickers.add(unit);
		JPanel weatherTop = new JPanel(new BorderLayout(4, 0));
		weatherTop.add(weatherStyle, BorderLayout.CENTER);
		weatherTop.add(unit, BorderLayout.EAST);
		JPanel weatherCard = new JPanel(new BorderLayout(0, 2));
		weatherCard.add(weatherTop, BorderLayout.NORTH);
		weatherCard.add(sunPlaceRow(), BorderLayout.CENTER);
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
		options.add(compactRow, "compact");
		options.add(clockCard, "clock");
		options.add(dateCard, "date");
		options.add(weatherCard, "weather");
		options.add(new JPanel(), "none");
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
		reading.setPreferredSize(new java.awt.Dimension(240, reading.getPreferredSize().height));
		reading.setHorizontalAlignment(SwingConstants.CENTER);
		readingLabels.put(side, reading);
		c.insets = new Insets(0, 0, 0, 0);
		p.add(reading, c);
		return p;
	}

	/** Both sides' C/F pickers, kept in step. */
	private final java.util.List<JComboBox<String>> unitPickers = new java.util.ArrayList<>();

	/** "Weather data by Open-Meteo.com", opening their site, as their licence asks. */
	private JLabel creditLink()
	{
		JLabel credit = new JLabel("<html><a href=''>Weather data by Open-Meteo.com</a></html>");
		credit.setToolTipText("https://open-meteo.com/ (CC BY 4.0)");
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
						java.awt.Desktop.getDesktop().browse(java.net.URI.create("https://open-meteo.com/"));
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

	/** The sun clocks' place: latitude and longitude boxes, shared by both sides. */
	private final java.util.List<javax.swing.JTextField[]> placeFields = new java.util.ArrayList<>();

	private JPanel sunPlaceRow()
	{
		javax.swing.JTextField lat = new javax.swing.JTextField(6);
		javax.swing.JTextField lon = new javax.swing.JTextField(6);
		lat.setToolTipText("Your latitude, such as 51.5 (north positive). Leave both empty to guess from your time zone.");
		lon.setToolTipText("Your longitude, such as -0.1 (east positive). Leave both empty to guess from your time zone.");
		javax.swing.JTextField[] pair = {lat, lon};
		placeFields.add(pair);
		Runnable show = () ->
		{
			for (javax.swing.JTextField[] f : placeFields)
			{
				f[0].setText(Double.isFinite(settings.latitude()) ? Double.toString(settings.latitude()) : "");
				f[1].setText(Double.isFinite(settings.longitude()) ? Double.toString(settings.longitude()) : "");
			}
		};
		Runnable commit = () ->
		{
			double a = Settings.coordinate(lat.getText(), 90);
			double b = Settings.coordinate(lon.getText(), 180);
			settings.setLocation(a, b);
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
		show.run();
		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 0));
		row.add(new JLabel("Lat"));
		row.add(lat);
		row.add(new JLabel("Lon"));
		row.add(lon);
		row.setToolTipText("Where you are, for sunrise and sunset");
		return row;
	}

	private JPanel controls()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));

		tabs.addTab("Display", padded(displayControls()));
		tabs.addTab("System monitoring", padded(systemControls()));
		tabs.addTab("OSRS", padded(osrsControls()));
		tabs.addTab("Animations", padded(animationControls()));
		tabs.addTab("Timer", padded(timerControls()));
		tabs.setAlignmentX(CENTER_ALIGNMENT);
		p.add(tabs);
		p.add(Box.createVerticalStrut(8));

		JPanel buttons = new JPanel();
		JButton identify = new JButton("Identify");
		identify.setToolTipText("Show L and R on the modules for a few seconds");
		identify.addActionListener(e -> compositor.identify());
		JButton swap = new JButton("Swap sides");
		swap.setToolTipText("Use this if the left image shows on the right module");
		swap.addActionListener(e -> displays.swapSides());
		JButton quitButton = new JButton("Quit");
		quitButton.setToolTipText("Turn the displays off and stop the app");
		quitButton.addActionListener(e -> quit.run());
		buttons.add(identify);
		buttons.add(swap);
		buttons.add(quitButton);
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

	/** Settings for the system readings: how long each one shows in auto mode. */
	private JPanel systemControls()
	{
		JPanel p = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.insets = new Insets(0, 0, 6, 8);
		c.anchor = GridBagConstraints.WEST;
		javax.swing.JSpinner autoSeconds = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.autoSeconds(), 3, 120, 1));
		autoSeconds.setToolTipText("How long each reading shows when a side is set to \"Auto: rotate readings\"");
		autoSeconds.addChangeListener(e -> settings.setAutoSeconds((Integer) autoSeconds.getValue()));
		JPanel autoRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		autoRow.add(new JLabel("Rotate every"));
		autoRow.add(autoSeconds);
		autoRow.add(new JLabel("seconds"));
		addRow(p, c, new JLabel("Auto"), autoRow);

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
			JButton b = new JButton(preset + "");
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
		timerStatus.setFont(timerStatus.getFont().deriveFont(timerStatus.getFont().getSize2D() - 1f));
		JPanel status = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		status.add(timerStatus);
		p.add(Box.createVerticalStrut(6));
		p.add(status);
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
			readingLabels.get(side).setText(text);
		}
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
		tabs.setTitleAt(TIMER_TAB, counting ? "Timer  " + CountdownTimer.clockText(timer.remainingMs())
			+ (state == CountdownTimer.State.PAUSED ? " (paused)" : "") : "Timer");
		appStatus.setText(snap.appSending ? "An app (RuneLite) is sending images." : "No app is sending images right now.");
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
