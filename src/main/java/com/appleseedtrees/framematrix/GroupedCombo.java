package com.appleseedtrees.framematrix;

import java.awt.Component;
import java.awt.Font;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;

/**
 * A menu whose choices sit under headers, such as "Still bars". A header can't
 * be chosen: picking one moves to the first choice under it.
 */
final class GroupedCombo
{
	/** A header line in the menu. */
	static final class Header
	{
		final String text;

		Header(String text)
		{
			this.text = text;
		}

		@Override
		public String toString()
		{
			return text;
		}
	}

	private GroupedCombo()
	{
	}

	/**
	 * @param groups   header text to its choices, in menu order
	 * @param selected the choice to show first
	 * @param onPick   told each time the user picks a choice (never a header)
	 */
	static <T> JComboBox<Object> of(Map<String, List<T>> groups, T selected, Class<T> type, Consumer<T> onPick)
	{
		JComboBox<Object> box = new JComboBox<>();
		int rows = 0;
		for (Map.Entry<String, List<T>> g : groups.entrySet())
		{
			box.addItem(new Header(g.getKey()));
			rows++;
			for (T item : g.getValue())
			{
				box.addItem(item);
				rows++;
			}
		}
		box.setMaximumRowCount(Math.min(rows, 30));
		box.setSelectedItem(selected);
		box.setRenderer(new DefaultListCellRenderer()
		{
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index,
				boolean isSelected, boolean cellHasFocus)
			{
				boolean header = value instanceof Header;
				JLabel l = (JLabel) super.getListCellRendererComponent(list, header ? value.toString().toUpperCase() : value,
					index, isSelected && !header, cellHasFocus && !header);
				if (header)
				{
					l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize2D() - 1f));
					l.setEnabled(false);
				}
				else if (index >= 0)
				{
					// Indent the choices under their header; the closed menu shows them flush.
					l.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 14, 1, 4));
				}
				return l;
			}
		});
		Object[] last = {selected};
		box.addActionListener(e ->
		{
			Object item = box.getSelectedItem();
			if (item instanceof Header)
			{
				// Step past the header to the first choice under it. The combo box doesn't
				// fire again from inside its own event, so hand the choice on here.
				int i = box.getSelectedIndex();
				box.setSelectedIndex(Math.min(box.getItemCount() - 1, i + 1));
				item = box.getSelectedItem();
			}
			if (type.isInstance(item) && item != last[0])
			{
				last[0] = item;
				onPick.accept(type.cast(item));
			}
		});
		return box;
	}

	/** The style menu's groups: classic, animated bars, drawn bars and still bars. */
	static Map<String, List<Style>> styleGroups()
	{
		Map<String, List<Style>> groups = new java.util.LinkedHashMap<>();
		for (Style s : Style.values())
		{
			String group = s.animation() != null ? "Animated bars"
				: ExtraBars.draws(s) ? "Drawn bars"
				: StaticBars.draws(s) ? "Still bars"
				: "Classic";
			groups.computeIfAbsent(group, k -> new java.util.ArrayList<>()).add(s);
		}
		return groups;
	}

	/** The clock menu's groups: digits, faces and the ones that follow time passing in nature. */
	static Map<String, List<ClockStyle>> clockGroups()
	{
		Map<String, List<ClockStyle>> groups = new java.util.LinkedHashMap<>();
		groups.put("Digits", List.of(ClockStyle.SMALL_DIGITS, ClockStyle.BIG_DIGITS, ClockStyle.FLIP,
			ClockStyle.BINARY, ClockStyle.DOT_GRID));
		groups.put("Faces", List.of(ClockStyle.DIAL, ClockStyle.PENDULUM, ClockStyle.BARS));
		groups.put("Nature", List.of(ClockStyle.WATER, ClockStyle.HOURGLASS, ClockStyle.SUN_AND_MOON,
			ClockStyle.SUNRISE));
		return groups;
	}
}
