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
import javax.swing.ButtonGroup;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The Quests and Diaries windows of New plan: a list of the quests and miniquests, or the achievement diaries,
 * you have not done yet, with a search box and a filter. Choose one; the New plan window then gets the levels it needs.
 */
final class QuestChooser
{
	private static final String[] QUEST_FILTER = {"All quests", "Free-to-play", "Members", "Miniquests"};
	private static final String[] DIARY_FILTER = {"All tiers", "Easy", "Medium", "Hard", "Elite"};

	private QuestChooser()
	{
	}

	/**
	 * Shows the quests (or, with diaries set, the achievement diaries), with chosen selected. Returns the one chosen,
	 * or null when cancelled or nothing was chosen.
	 */
	static Requirements.Item show(Component parent, Requirements.Progress progress, String chosen, boolean diaries,
		Predicate<Requirements.Item> needsLevels)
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
		Map<Requirements.Item, JRadioButton> boxes = new LinkedHashMap<>();
		ButtonGroup choices = new ButtonGroup();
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
			JRadioButton box = new JRadioButton(item.name(), item.key.equals(chosen));
			choices.add(box);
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

		JTextField search = new JTextField();
		JComboBox<String> show = new JComboBox<>(diaries ? DIARY_FILTER : QUEST_FILTER);
		Runnable filter = () ->
		{
			String text = search.getText().trim().toLowerCase(Locale.ROOT);
			int kind = show.getSelectedIndex();
			for (Map.Entry<Requirements.Item, JRadioButton> entry : boxes.entrySet())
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
				for (Map.Entry<Requirements.Item, JRadioButton> entry : boxes.entrySet())
				{
					any |= entry.getKey().group() == header.getKey() && entry.getValue().isVisible();
				}
				header.getValue().setVisible(any);
			}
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
		top.add(new JLabel("<html>Choose the " + (diaries ? "diary" : "quest") + " you want to do. Only the ones you "
			+ "have not done and still need levels for are listed. Its levels, also for quests you must do first, are "
			+ "filled in.</html>"),
			BorderLayout.NORTH);
		top.add(new JLabel("Search:"), BorderLayout.WEST);
		top.add(search, BorderLayout.CENTER);
		top.add(show, BorderLayout.EAST);

		JScrollPane scroll = new JScrollPane(list);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.setPreferredSize(new Dimension(380, 420));
		scroll.getVerticalScrollBar().setUnitIncrement(16);

		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(top, BorderLayout.NORTH);
		content.add(scroll, BorderLayout.CENTER);

		int answer = JOptionPane.showConfirmDialog(parent, content, title, JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE);
		if (answer != JOptionPane.OK_OPTION)
		{
			return null;
		}
		for (Map.Entry<Requirements.Item, JRadioButton> entry : boxes.entrySet())
		{
			if (entry.getValue().isSelected())
			{
				return entry.getKey();
			}
		}
		return null;
	}
}
