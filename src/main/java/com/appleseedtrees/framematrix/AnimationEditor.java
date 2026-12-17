package com.appleseedtrees.framematrix;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/**
 * The animation maker: draw each frame pixel by pixel at the brightness you
 * pick, add frames, set how long each shows and whether it loops or bounces,
 * and watch it play while you draw.
 */
final class AnimationEditor extends JDialog
{
	private enum Tool
	{
		PENCIL, ERASER, FILL
	}

	private final AnimationLibrary library;
	private final AnimationDraft draft;
	/** The name this animation was saved under when the editor opened, or null for a new one. */
	private String savedName;
	private Tool tool = Tool.PENCIL;
	private int brush = 255;
	private boolean onion = true;

	private final PixelCanvas canvas = new PixelCanvas();
	private final MatrixPreview preview = new MatrixPreview();
	private final JLabel frameLabel = new JLabel(" ");
	private final JLabel brushLabel = new JLabel(" ");
	private final JSlider brushSlider = new JSlider(1, 100, 100);
	private final JTextField nameField = new JTextField(16);
	private final JButton undoButton = new JButton("Undo");
	private final JButton redoButton = new JButton("Redo");
	private final long started = System.currentTimeMillis();

	/** Open the maker on a saved animation, or on a blank one when {@code from} is null. */
	AnimationEditor(Window owner, AnimationLibrary library, CustomAnimation from)
	{
		super(owner, "Animation maker", ModalityType.MODELESS);
		this.library = library;
		this.draft = from == null ? new AnimationDraft() : new AnimationDraft(from);
		this.savedName = from == null ? null : from.name();
		setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		addWindowListener(new java.awt.event.WindowAdapter()
		{
			@Override
			public void windowClosing(java.awt.event.WindowEvent e)
			{
				close();
			}
		});

		JPanel content = new JPanel(new BorderLayout(16, 0));
		content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
		content.add(canvasPanel(), BorderLayout.WEST);
		content.add(controls(), BorderLayout.CENTER);
		setContentPane(content);
		keys();
		pack();
		setLocationRelativeTo(owner);

		// The preview plays the animation as the modules would, while you draw.
		Timer play = new Timer(40, e -> preview.setImage(
			draft.build().render((System.currentTimeMillis() - started) / 1000.0, Side.LEFT), Shading.defaults()));
		play.start();
		addWindowListener(new java.awt.event.WindowAdapter()
		{
			@Override
			public void windowClosed(java.awt.event.WindowEvent e)
			{
				play.stop();
			}
		});
		refreshView();
	}

	private JPanel canvasPanel()
	{
		JPanel p = new JPanel(new BorderLayout(0, 6));
		p.add(canvas, BorderLayout.CENTER);
		JLabel hint = new JLabel("<html>Click or drag to draw.<br>Right-click erases.<br>Alt-click picks up a brightness.</html>");
		hint.setFont(hint.getFont().deriveFont(hint.getFont().getSize2D() - 1f));
		hint.setEnabled(false);
		p.add(hint, BorderLayout.SOUTH);
		return p;
	}

	private JPanel controls()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));

		// Name and save.
		JPanel nameRow = row();
		nameRow.add(new JLabel("Name"));
		nameField.setText(draft.name());
		nameRow.add(nameField);
		JButton save = new JButton("Save");
		save.addActionListener(e -> save());
		nameRow.add(save);
		p.add(section("Animation", nameRow));

		// Tools and brightness.
		JPanel toolRow = row();
		ButtonGroup tools = new ButtonGroup();
		for (Tool t : Tool.values())
		{
			JToggleButton b = new JToggleButton(t == Tool.PENCIL ? "Pencil" : t == Tool.ERASER ? "Eraser" : "Fill");
			b.setToolTipText(t == Tool.FILL ? "Fill the touching area of one brightness" : null);
			b.setSelected(t == tool);
			b.addActionListener(e -> tool = t);
			tools.add(b);
			toolRow.add(b);
		}
		undoButton.addActionListener(e -> edit(draft::undo));
		redoButton.addActionListener(e -> edit(draft::redo));
		toolRow.add(Box.createHorizontalStrut(10));
		toolRow.add(undoButton);
		toolRow.add(redoButton);

		JPanel brushRow = row();
		brushLabel.setPreferredSize(new Dimension(110, brushLabel.getPreferredSize().height));
		brushRow.add(brushLabel);
		brushSlider.addChangeListener(e ->
		{
			brush = Math.max(1, (int) Math.round(brushSlider.getValue() * 2.55));
			refreshView();
		});
		brushRow.add(brushSlider);
		for (int pct : new int[] {10, 25, 50, 100})
		{
			JButton b = new JButton(pct + "%");
			b.setMargin(new Insets(2, 6, 2, 6));
			b.addActionListener(e -> brushSlider.setValue(pct));
			brushRow.add(b);
		}
		JPanel drawing = new JPanel();
		drawing.setLayout(new BoxLayout(drawing, BoxLayout.Y_AXIS));
		drawing.add(toolRow);
		drawing.add(brushRow);
		p.add(section("Draw", drawing));

		// This frame: clear, fill, move and mirror.
		JPanel frameEdit = row();
		JButton clear = new JButton("Clear");
		clear.addActionListener(e -> edit(() -> draft.fillAll(0)));
		JButton fillAll = new JButton("Fill all");
		fillAll.setToolTipText("Set every pixel to the brush brightness");
		fillAll.addActionListener(e -> edit(() -> draft.fillAll(brush)));
		frameEdit.add(clear);
		frameEdit.add(fillAll);
		frameEdit.add(Box.createHorizontalStrut(8));
		frameEdit.add(new JLabel("Move"));
		frameEdit.add(button("\u2191", "Move everything up a row (it wraps round)", () -> draft.shift(0, -1)));
		frameEdit.add(button("\u2193", "Move everything down a row", () -> draft.shift(0, 1)));
		frameEdit.add(button("\u2190", "Move everything left a column", () -> draft.shift(-1, 0)));
		frameEdit.add(button("\u2192", "Move everything right a column", () -> draft.shift(1, 0)));
		frameEdit.add(button("Mirror", "Flip the frame left to right", draft::flip));

		// Frames: step through, add, duplicate, delete, reorder.
		JPanel frameNav = row();
		frameNav.add(button("\u25C0", "Previous frame", () -> draft.select(draft.current() - 1)));
		frameLabel.setHorizontalAlignment(SwingConstants.CENTER);
		frameLabel.setPreferredSize(new Dimension(100, frameLabel.getPreferredSize().height));
		frameNav.add(frameLabel);
		frameNav.add(button("\u25B6", "Next frame", () -> draft.select(draft.current() + 1)));
		frameNav.add(Box.createHorizontalStrut(8));
		frameNav.add(button("Add", "A new dark frame after this one", draft::addFrame));
		frameNav.add(button("Duplicate", "A copy of this frame after it, to change a little", draft::duplicateFrame));
		frameNav.add(button("Delete", "Remove this frame", draft::deleteFrame));
		JPanel frameOrder = row();
		frameOrder.add(button("Earlier", "Move this frame one place earlier", () -> draft.moveFrame(-1)));
		frameOrder.add(button("Later", "Move this frame one place later", () -> draft.moveFrame(1)));
		JCheckBox onionBox = new JCheckBox("Show the previous frame faintly", onion);
		onionBox.addActionListener(e ->
		{
			onion = onionBox.isSelected();
			canvas.repaint();
		});
		frameOrder.add(onionBox);
		JPanel frames = new JPanel();
		frames.setLayout(new BoxLayout(frames, BoxLayout.Y_AXIS));
		frames.add(frameNav);
		frames.add(frameOrder);
		frames.add(frameEdit);
		p.add(section("Frames", frames));

		// Playback: frame time and loop or bounce, with the preview.
		JPanel playRow = row();
		playRow.add(new JLabel("Each frame"));
		JSpinner ms = new JSpinner(new SpinnerNumberModel(draft.frameMs(), CustomAnimation.MIN_FRAME_MS,
			CustomAnimation.MAX_FRAME_MS, 10));
		ms.setToolTipText("How long each frame shows, in milliseconds (1000 is one second)");
		ms.addChangeListener(e -> draft.setFrameMs((Integer) ms.getValue()));
		playRow.add(ms);
		playRow.add(new JLabel("ms"));
		JComboBox<Playback> playback = new JComboBox<>(Playback.values());
		playback.setSelectedItem(draft.playback());
		playback.setToolTipText("Loop starts again from the first frame; Bounce plays forward then backward");
		playback.addActionListener(e -> draft.setPlayback((Playback) playback.getSelectedItem()));
		playRow.add(playback);
		JPanel playing = new JPanel(new BorderLayout(10, 0));
		playing.add(playRow, BorderLayout.NORTH);
		JPanel previewRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
		previewRow.add(preview);
		playing.add(previewRow, BorderLayout.CENTER);
		p.add(section("Playback", playing));
		return p;
	}

	private static JPanel row()
	{
		JPanel r = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
		r.setAlignmentX(LEFT_ALIGNMENT);
		return r;
	}

	private static JPanel section(String title, JComponent inner)
	{
		JPanel s = new JPanel(new BorderLayout());
		s.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(title),
			BorderFactory.createEmptyBorder(2, 4, 4, 4)));
		s.add(inner, BorderLayout.CENTER);
		s.setAlignmentX(LEFT_ALIGNMENT);
		s.setMaximumSize(new Dimension(Integer.MAX_VALUE, s.getPreferredSize().height));
		return s;
	}

	private JButton button(String text, String tip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setToolTipText(tip);
		b.setMargin(new Insets(2, 8, 2, 8));
		b.addActionListener(e -> edit(action));
		return b;
	}

	/** Run a change to the drawing, then redraw everything that shows it. */
	private void edit(Runnable change)
	{
		change.run();
		refreshView();
	}

	private void refreshView()
	{
		frameLabel.setText("Frame " + (draft.current() + 1) + " of " + draft.frameCount());
		brushLabel.setText("Brightness " + Math.round(brush / 2.55) + "%");
		undoButton.setEnabled(draft.canUndo());
		redoButton.setEnabled(draft.canRedo());
		canvas.repaint();
	}

	private void keys()
	{
		bind("control Z", draft::undo);
		bind("control Y", draft::redo);
		bind("control shift Z", draft::redo);
		bind("PAGE_UP", () -> draft.select(draft.current() - 1));
		bind("PAGE_DOWN", () -> draft.select(draft.current() + 1));
		getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
			.put(KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK), "save");
		getRootPane().getActionMap().put("save", new AbstractAction()
		{
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e)
			{
				save();
			}
		});
	}

	private void bind(String key, Runnable action)
	{
		getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
		getRootPane().getActionMap().put(key, new AbstractAction()
		{
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e)
			{
				edit(action);
			}
		});
	}

	/** Save under the name in the box. Returns false if the user backed out or it failed. */
	private boolean save()
	{
		String name = CustomAnimation.cleanName(nameField.getText());
		if (nameField.getText().trim().isEmpty())
		{
			String typed = JOptionPane.showInputDialog(this, "Name this animation", "Save animation",
				JOptionPane.PLAIN_MESSAGE);
			if (typed == null || typed.trim().isEmpty())
			{
				return false;
			}
			name = CustomAnimation.cleanName(typed);
		}
		boolean renamed = savedName == null || !savedName.equalsIgnoreCase(name);
		if (renamed && library.get(name) != null)
		{
			int answer = JOptionPane.showConfirmDialog(this,
				"You already have an animation called \u201C" + name + "\u201D. Replace it?", "Save animation",
				JOptionPane.OK_CANCEL_OPTION);
			if (answer != JOptionPane.OK_OPTION)
			{
				return false;
			}
		}
		draft.setName(name);
		nameField.setText(name);
		try
		{
			library.save(draft.build());
			draft.markSaved();
			savedName = name;
			return true;
		}
		catch (IOException e)
		{
			JOptionPane.showMessageDialog(this, "Couldn't save the animation: " + e.getMessage(),
				"Save animation", JOptionPane.ERROR_MESSAGE);
			return false;
		}
	}

	private void close()
	{
		if (draft.dirty() || !nameField.getText().trim().equals(draft.name()))
		{
			int answer = JOptionPane.showConfirmDialog(this, "Save your changes before closing?",
				"Animation maker", JOptionPane.YES_NO_CANCEL_OPTION);
			if (answer == JOptionPane.CANCEL_OPTION || answer == JOptionPane.CLOSED_OPTION)
			{
				return;
			}
			if (answer == JOptionPane.YES_OPTION && !save())
			{
				return;
			}
		}
		dispose();
	}

	/** The big grid you draw on: one square per pixel, lit as bright as it will be. */
	private final class PixelCanvas extends JComponent
	{
		private static final int CELL = 16;
		private boolean erasing;

		PixelCanvas()
		{
			Dimension size = new Dimension(Frame.WIDTH * CELL + 1, Frame.HEIGHT * CELL + 1);
			setPreferredSize(size);
			setMinimumSize(size);
			MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					int x = e.getX() / CELL;
					int y = e.getY() / CELL;
					if (x >= Frame.WIDTH || y >= Frame.HEIGHT)
					{
						return;
					}
					if (e.isAltDown())
					{
						// Pick up this pixel's brightness for the brush.
						int level = draft.level(x, y);
						if (level > 0)
						{
							brushSlider.setValue(Math.max(1, (int) Math.round(level / 2.55)));
						}
						return;
					}
					erasing = javax.swing.SwingUtilities.isRightMouseButton(e) || tool == Tool.ERASER;
					if (tool == Tool.FILL && !erasing)
					{
						edit(() -> draft.fill(x, y, brush));
						return;
					}
					draft.checkpoint();
					paintAt(e);
				}

				@Override
				public void mouseDragged(MouseEvent e)
				{
					if (tool != Tool.FILL || erasing)
					{
						paintAt(e);
					}
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		private void paintAt(MouseEvent e)
		{
			if (e.isAltDown())
			{
				return;
			}
			draft.paint(e.getX() / CELL, e.getY() / CELL, erasing ? 0 : brush);
			refreshView();
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(0x16, 0x16, 0x18));
			g.fillRect(0, 0, Frame.WIDTH * CELL + 1, Frame.HEIGHT * CELL + 1);
			byte[] f = draft.frame();
			byte[] before = onion ? draft.previousFrame() : null;
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				for (int y = 0; y < Frame.HEIGHT; y++)
				{
					int level = f[Frame.index(x, y)] & 0xFF;
					int px = x * CELL;
					int py = y * CELL;
					if (level > 0)
					{
						// Levels are close to how bright a pixel looks, so draw them as they are.
						int v = 50 + (int) Math.round(205 * level / 255.0);
						g.setColor(new Color(v, v, Math.min(255, v + 10)));
						g.fillRect(px + 1, py + 1, CELL - 1, CELL - 1);
					}
					else
					{
						g.setColor(new Color(0x26, 0x26, 0x2a));
						g.fillRect(px + 1, py + 1, CELL - 1, CELL - 1);
						if (before != null && (before[Frame.index(x, y)] & 0xFF) > 0)
						{
							// Onion skin: where the previous frame was lit, a faint outline.
							g.setColor(new Color(0x4a, 0x7a, 0xb0));
							g.drawRect(px + 3, py + 3, CELL - 7, CELL - 7);
						}
					}
				}
			}
			// A brighter line every 5 rows, to help count.
			g.setColor(new Color(0x3a, 0x3a, 0x40));
			for (int y = 5; y < Frame.HEIGHT; y += 5)
			{
				g.drawLine(0, y * CELL, Frame.WIDTH * CELL, y * CELL);
			}
			g.dispose();
		}
	}
}
