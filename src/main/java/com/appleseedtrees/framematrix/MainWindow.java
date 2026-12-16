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
 * The app's window: a live preview of both modules, what each side shows,
 * brightness, and the side controls. Closing it hides it; the displays keep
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
	private final JLabel appStatus = new JLabel("No app is sending images right now.");
	private boolean shownOnce;
	private final java.util.function.Supplier<String> gameStatus;
	private final JLabel gameLabel = new JLabel(" ");
	private final JLabel timerStatus = new JLabel(" ");
	private final JButton timerPause = new JButton("Pause");
	private final JButton timerCancel = new JButton("Cancel");

	MainWindow(Compositor compositor, DisplayManager displays, Settings settings,
		java.util.function.Supplier<String> gameStatus, Runnable quit)
	{
		super("Frame Matrix Control");
		this.gameStatus = gameStatus;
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
		JComboBox<Source> picker = new JComboBox<>(Source.values());
		// Show every choice without scrolling, so Compact and Off are easy to find.
		picker.setMaximumRowCount(Source.values().length);
		picker.setSelectedItem(settings.source(side));
		c.insets = new Insets(0, 0, 6, 0);
		c.fill = GridBagConstraints.HORIZONTAL;
		p.add(picker, c);

		JComboBox<Style> style = new JComboBox<>(Style.values());
		style.setSelectedItem(settings.style(side));
		style.setToolTipText("How the reading is drawn");
		style.addActionListener(e -> settings.setStyle(side, (Style) style.getSelectedItem()));
		stylePickers.put(side, style);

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

		// The row under "Shows" holds the style picker or the compact pickers.
		java.awt.CardLayout cards = new java.awt.CardLayout();
		JPanel options = new JPanel(cards);
		options.add(style, "style");
		options.add(compactRow, "compact");
		c.insets = new Insets(0, 0, 4, 0);
		p.add(options, c);

		Runnable showOptions = () ->
		{
			Source chosen = settings.source(side);
			cards.show(options, chosen == Source.COMPACT ? "compact" : "style");
			style.setEnabled(chosen.metric() != null);
		};
		picker.addActionListener(e ->
		{
			settings.setSource(side, (Source) picker.getSelectedItem());
			showOptions.run();
		});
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

	private JPanel controls()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));

		JPanel brightness = new JPanel(new BorderLayout(8, 0));
		brightness.add(brightnessLabel, BorderLayout.WEST);
		JSlider slider = new JSlider(1, 100, settings.brightness());
		slider.addChangeListener(e ->
		{
			settings.setBrightness(slider.getValue());
			updateBrightnessLabel();
		});
		brightness.add(slider, BorderLayout.CENTER);
		updateBrightnessLabel();
		p.add(brightness);
		p.add(Box.createVerticalStrut(8));
		p.add(batteryControls());
		p.add(Box.createVerticalStrut(8));
		p.add(timerControls());
		p.add(Box.createVerticalStrut(8));

		// RuneLite readings come from the ESP32 XP Tracker plugin's local web server.
		JPanel game = new JPanel(new BorderLayout(8, 0));
		game.add(new JLabel("RuneLite port"), BorderLayout.WEST);
		javax.swing.JSpinner port = new javax.swing.JSpinner(
			new javax.swing.SpinnerNumberModel(settings.gamePort(), 1, 65535, 1));
		port.setEditor(new javax.swing.JSpinner.NumberEditor(port, "#"));
		port.setToolTipText("The \"Server Port\" setting of the ESP32 XP Tracker plugin in RuneLite (8080 unless you changed it)");
		port.addChangeListener(e -> settings.setGamePort((Integer) port.getValue()));
		game.add(port, BorderLayout.CENTER);
		gameLabel.setFont(gameLabel.getFont().deriveFont(gameLabel.getFont().getSize2D() - 1f));
		game.add(gameLabel, BorderLayout.SOUTH);
		p.add(game);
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

	/** On battery at or below a charge: keep as is, dim to half, or turn the modules off. */
	private JPanel batteryControls()
	{
		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 0));
		row.add(new JLabel("On battery at or below"));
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
		row.add(new JLabel("Timer"));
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
		timerStatus.setFont(timerStatus.getFont().deriveFont(timerStatus.getFont().getSize2D() - 1f));
		options.add(timerStatus);
		p.add(options);
		return p;
	}

	private void updateBrightnessLabel()
	{
		brightnessLabel.setText("Brightness " + settings.brightness() + "%");
	}

	private void refresh()
	{
		if (!isShowing())
		{
			return;
		}
		Compositor.Snapshot snap = compositor.snapshot();
		Map<Side, String> ports = displays.ports();
		for (Side side : Side.values())
		{
			previews.get(side).setImage(snap.image(side));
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
			else if (source == Source.COMPACT)
			{
				Metric a = settings.compact(side, 0);
				Metric b = settings.compact(side, 1);
				text = a.brief(compositor.reading(a)) + "  |  " + b.brief(compositor.reading(b));
			}
			readingLabels.get(side).setText(text);
		}
		gameLabel.setText(gameStatus.get());
		CountdownTimer timer = compositor.countdown();
		CountdownTimer.State state = timer.state();
		timerStatus.setText(timer.describe());
		timerPause.setText(state == CountdownTimer.State.PAUSED ? "Resume" : "Pause");
		timerPause.setEnabled(state == CountdownTimer.State.RUNNING || state == CountdownTimer.State.PAUSED);
		timerCancel.setText(state == CountdownTimer.State.ENDING || state == CountdownTimer.State.DONE ? "Dismiss" : "Cancel");
		timerCancel.setEnabled(state != CountdownTimer.State.IDLE && state != CountdownTimer.State.FADING);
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
