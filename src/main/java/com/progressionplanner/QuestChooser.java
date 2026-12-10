package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The Quests and Diaries windows of New plan: a list of the quests and miniquests, or the achievement diaries,
 * you have not done yet, with a search box and a filter. Tick one or more; the New plan window then gets the levels
 * they need together.
 */
final class QuestChooser
{
	private static final String[] QUEST_FILTER = {"All quests", "Free-to-play", "Members", "Miniquests"};
	private static final String[] DIARY_FILTER = {"All tiers", "Easy", "Medium", "Hard", "Elite"};

	private QuestChooser()
	{
	}

	// Width of the explanation and the list, so the window stays narrow
	private static final int TEXT_WIDTH = 300;

	/**
	 * Shows the quests (or, with diaries set, the achievement diaries), with the keys in chosen ticked. Returns the
	 * ones ticked (empty when none), or null when cancelled.
	 */
	static List<Requirements.Item> show(Component parent, Requirements.Progress progress, java.util.Set<String> chosen,
		boolean diaries, Predicate<Requirements.Item> needsLevels)
	{
		String title = diaries ? "Achievement diaries" : "Quests";
		List<Requirements.Item> open = new ArrayList<>();
		for (Requirements.Item item : Requirements.open(progress))
		{
			// Only what still needs a level you do not have: the rest has nothing to plan
			if (item.isDiary() == diaries && needsLevels.test(item))
			{
				open.add(item);
			}
		}
		Map<Requirements.Item, javax.swing.JCheckBox> boxes = new LinkedHashMap<>();
		JPanel list = new JPanel();
		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		Map<Requirements.Group, JLabel> headers = new EnumMap<>(Requirements.Group.class);
		for (Requirements.Item item : open)
		{
			Requirements.Group group = item.group();
			if (!headers.containsKey(group))
			{
				JLabel header = new JLabel(group.title);
				header.setFont(Ui.font(Font.BOLD, 0f));
				header.setBorder(BorderFactory.createEmptyBorder(headers.isEmpty() ? 0 : 8, 2, 2, 0));
				header.setAlignmentX(Component.LEFT_ALIGNMENT);
				headers.put(group, header);
				list.add(header);
			}
			javax.swing.JCheckBox box = new javax.swing.JCheckBox(item.name(), chosen.contains(item.key));
			box.setAlignmentX(Component.LEFT_ALIGNMENT);
			boxes.put(item, box);
			list.add(box);
		}
		if (boxes.isEmpty())
		{
			JOptionPane.showMessageDialog(parent, diaries ? "You have every level for the diaries you have not done yet!"
				: "You have every level for the quests you have not done yet!",
				title, JOptionPane.INFORMATION_MESSAGE);
			return null;
		}

		// Shown when the search and filter leave nothing
		JLabel nothing = new JLabel("No " + (diaries ? "diaries" : "quests") + " match your search.");
		nothing.setForeground(Ui.DIM);
		nothing.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 0));
		nothing.setAlignmentX(Component.LEFT_ALIGNMENT);
		nothing.setVisible(false);
		list.add(nothing);

		JTextField search = new JTextField();
		JComboBox<String> show = new JComboBox<>(diaries ? DIARY_FILTER : QUEST_FILTER);
		Runnable filter = () ->
		{
			String text = search.getText().trim().toLowerCase(Locale.ROOT);
			int kind = show.getSelectedIndex();
			for (Map.Entry<Requirements.Item, javax.swing.JCheckBox> entry : boxes.entrySet())
			{
				Requirements.Item item = entry.getKey();
				boolean kindFits = kind == 0 || (diaries
					? item.name().contains(" " + DIARY_FILTER[kind] + " ")
					: item.group() == Requirements.Group.values()[kind - 1]);
				entry.getValue().setVisible(kindFits && item.name().toLowerCase(Locale.ROOT).contains(text));
			}
			// A heading only shows when something under it does
			for (Map.Entry<Requirements.Group, JLabel> header : headers.entrySet())
			{
				boolean any = false;
				for (Map.Entry<Requirements.Item, javax.swing.JCheckBox> entry : boxes.entrySet())
				{
					any |= entry.getKey().group() == header.getKey() && entry.getValue().isVisible();
				}
				header.getValue().setVisible(any);
			}
			boolean shown = false;
			for (javax.swing.JCheckBox box : boxes.values())
			{
				shown |= box.isVisible();
			}
			nothing.setVisible(!shown);
			list.revalidate();
			list.repaint();
		};
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				filter.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				filter.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				filter.run();
			}
		});
		show.addActionListener(e -> filter.run());

		JPanel top = new JPanel(new BorderLayout(6, 4));
		// A short explanation, wrapped, so the window stays small
		top.add(new JLabel("<html><body style='width: " + TEXT_WIDTH + "px'>Tick one or more " + (diaries ? "diaries" : "quests")
			+ " (double-click one to tick it and close). Their levels" + (diaries ? "" : ", and those of the quests "
			+ "before them,") + " are filled in together.</body></html>"), BorderLayout.NORTH);
		top.add(new JLabel("Search:"), BorderLayout.WEST);
		top.add(search, BorderLayout.CENTER);
		top.add(show, BorderLayout.EAST);

		JScrollPane scroll = new JScrollPane(list);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setPreferredSize(new Dimension(TEXT_WIDTH + 20, 320));
		scroll.getVerticalScrollBar().setUnitIncrement(16);

		// What is ticked, also when it is scrolled out of sight
		JLabel tickedLine = new JLabel(" ");
		Runnable showTicked = () ->
		{
			List<Requirements.Item> ticked = new ArrayList<>();
			boxes.forEach((item, box) ->
			{
				if (box.isSelected())
				{
					ticked.add(item);
				}
			});
			tickedLine.setText(ticked.isEmpty() ? "Nothing ticked" : "Ticked: " + PlanDialog.names(ticked));
		};
		boxes.values().forEach(box -> box.addItemListener(e -> showTicked.run()));
		showTicked.run();

		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(top, BorderLayout.NORTH);
		content.add(scroll, BorderLayout.CENTER);
		content.add(tickedLine, BorderLayout.SOUTH);

		JOptionPane pane = new JOptionPane(content, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
		// Double-click a quest to choose it at once
		for (javax.swing.JCheckBox box : boxes.values())
		{
			box.addMouseListener(new java.awt.event.MouseAdapter()
			{
				@Override
				public void mouseClicked(java.awt.event.MouseEvent e)
				{
					if (e.getClickCount() == 2 && e.getButton() == java.awt.event.MouseEvent.BUTTON1)
					{
						box.setSelected(true);
						pane.setValue(JOptionPane.OK_OPTION);
					}
				}
			});
		}
		javax.swing.JDialog dialog = pane.createDialog(parent, title);
		dialog.addWindowListener(new java.awt.event.WindowAdapter()
		{
			@Override
			public void windowOpened(java.awt.event.WindowEvent e)
			{
				search.requestFocusInWindow();
			}
		});
		dialog.setVisible(true);
		dialog.dispose();
		Object answer = pane.getValue();
		if (!(answer instanceof Integer) || (Integer) answer != JOptionPane.OK_OPTION)
		{
			return null;
		}
		List<Requirements.Item> ticked = new ArrayList<>();
		for (Map.Entry<Requirements.Item, javax.swing.JCheckBox> entry : boxes.entrySet())
		{
			if (entry.getValue().isSelected())
			{
				ticked.add(entry.getKey());
			}
		}
		return ticked;
	}
}
