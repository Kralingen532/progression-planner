package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JRadioButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import net.runelite.api.Skill;

/**
 * Ready-made goals for the New plan window ("Templates"): a base level for every skill, the levels for well-known
 * quest unlocks, every quest (quest cape), or every diary of a tier. They fill in levels like Quests and Diaries do.
 */
final class Templates
{
	/**
	 * Quest unlocks: the name shown, and the quest whose levels (with every quest before it) it needs.
	 */
	private static final String[][] UNLOCKS = {
		{"Barrows gloves (Recipe for Disaster)", "RECIPE_FOR_DISASTER"},
		{"Prifddinas (Song of the Elves)", "SONG_OF_THE_ELVES"},
		{"Fairy rings (Fairytale II)", "FAIRYTALE_II__CURE_A_QUEEN"},
		{"Ancient Magicks (Desert Treasure I)", "DESERT_TREASURE_I"},
		{"Lunar spellbook (Lunar Diplomacy)", "LUNAR_DIPLOMACY"},
		{"Piety (King's Ransom)", "KINGS_RANSOM"},
		{"Dragon Slayer II", "DRAGON_SLAYER_II"},
		{"Monkey Madness II", "MONKEY_MADNESS_II"},
		{"Neitiznot faceguard (The Fremennik Exiles)", "THE_FREMENNIK_EXILES"},
		{"Desert Treasure II", "DESERT_TREASURE_II__THE_FALLEN_EMPIRE"},
	};
	private static final String[] TIERS = {"Easy", "Medium", "Hard", "Elite"};

	private Templates()
	{
	}

	/**
	 * What was chosen: the levels to set, and the names of the chosen templates.
	 */
	static final class Choice
	{
		final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		final List<String> names = new ArrayList<>();
		// The quests and diaries chosen (their keys), for the plan's checkpoints
		final List<String> sources = new ArrayList<>();
	}

	/**
	 * Shows the window. Null when cancelled or nothing was chosen.
	 */
	static Choice show(Component parent, Requirements.Progress progress, boolean boosts,
		Predicate<Collection<Requirements.Item>> needsLevels)
	{
		return show(parent, progress, boosts, needsLevels, false);
	}

	/**
	 * Shows the window, with the base level already chosen when baseFirst (the quick start's "Base level" button).
	 */
	static Choice show(Component parent, Requirements.Progress progress, boolean boosts,
		Predicate<Collection<Requirements.Item>> needsLevels, boolean baseFirst)
	{
		JPanel rows = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.anchor = GridBagConstraints.WEST;
		c.insets = new Insets(1, 0, 1, 0);

		// One template at a time
		ButtonGroup group = new ButtonGroup();
		JRadioButton base = new JRadioButton("Base level: every skill to at least");
		group.add(base);
		JSpinner baseLevel = new JSpinner(new SpinnerNumberModel(50, 2, 99, 1));
		JPanel baseRow = new JPanel(new BorderLayout(6, 0));
		baseRow.add(base, BorderLayout.WEST);
		baseRow.add(baseLevel, BorderLayout.CENTER);
		base.setSelected(baseFirst);
		rows.add(heading("Levels", false), c);
		rows.add(baseRow, c);

		// Only templates that still need a level you do not have: the rest has nothing to plan
		Map<JRadioButton, String> unlocks = new LinkedHashMap<>();
		for (String[] unlock : UNLOCKS)
		{
			Requirements.Item item = Requirements.get(unlock[1]);
			if (item == null || progress.finished.contains(unlock[1]) || !needsLevels.test(List.of(item)))
			{
				continue;
			}
			JRadioButton box = new JRadioButton(unlock[0]);
			group.add(box);
			unlocks.put(box, unlock[1]);
		}
		JRadioButton questCape = new JRadioButton("Quest cape (every quest)");
		boolean capeNeedsLevels = needsLevels.test(open(progress, item -> !item.isDiary() && !item.miniquest));
		if (!unlocks.isEmpty() || capeNeedsLevels)
		{
			rows.add(heading("Quest unlocks", true), c);
			unlocks.keySet().forEach(box -> rows.add(box, c));
			if (capeNeedsLevels)
			{
				group.add(questCape);
				rows.add(questCape, c);
			}
		}

		Map<JRadioButton, String> tiers = new LinkedHashMap<>();
		for (String tier : TIERS)
		{
			if (!needsLevels.test(open(progress, item -> item.isDiary() && item.name().contains(" " + tier + " "))))
			{
				continue;
			}
			JRadioButton box = new JRadioButton("Every " + tier + " diary" + ("Elite".equals(tier)
				? " (achievement diary cape)" : ""));
			group.add(box);
			tiers.put(box, tier);
		}
		if (!tiers.isEmpty())
		{
			rows.add(heading("Achievement diaries", true), c);
			tiers.keySet().forEach(box -> rows.add(box, c));
		}

		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(new JLabel("<html>Choose a template. Its levels are filled in; quests and diaries "
			+ "you have done are left out. Templates you already have every level for are not listed.</html>"), BorderLayout.NORTH);
		content.add(rows, BorderLayout.CENTER);
		if (JOptionPane.showConfirmDialog(parent, content, "Templates", JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
		{
			return null;
		}

		Choice choice = new Choice();
		List<Requirements.Item> items = new ArrayList<>();
		if (base.isSelected())
		{
			int level = (Integer) baseLevel.getValue();
			for (Skill skill : Skill.values())
			{
				if (skill != Skill.OVERALL)
				{
					choice.levels.put(skill, level);
				}
			}
			choice.names.add("Base " + level);
		}
		unlocks.forEach((box, key) ->
		{
			if (box.isSelected())
			{
				items.add(Requirements.get(key));
				choice.names.add(box.getText());
			}
		});
		for (Requirements.Item item : Requirements.all())
		{
			boolean open = !progress.finished.contains(item.key);
			if (open && questCape.isSelected() && !item.isDiary() && !item.miniquest)
			{
				items.add(item);
			}
			for (Map.Entry<JRadioButton, String> tier : tiers.entrySet())
			{
				if (open && tier.getKey().isSelected() && item.isDiary()
					&& item.name().contains(" " + tier.getValue() + " "))
				{
					items.add(item);
				}
			}
		}
		if (questCape.isSelected())
		{
			choice.names.add("Quest cape");
		}
		tiers.forEach((box, tier) ->
		{
			if (box.isSelected())
			{
				choice.names.add("every " + tier + " diary");
			}
		});
		Requirements.levels(items, progress, boosts).forEach((skill, level) -> choice.levels.merge(skill, level,
			Math::max));
		for (Requirements.Item item : items)
		{
			if (item != null && !choice.sources.contains(item.key))
			{
				choice.sources.add(item.key);
			}
		}
		return choice.names.isEmpty() ? null : choice;
	}

	/**
	 * The quests or diaries of this kind that are not done yet.
	 */
	private static List<Requirements.Item> open(Requirements.Progress progress, Predicate<Requirements.Item> kind)
	{
		List<Requirements.Item> items = new ArrayList<>();
		for (Requirements.Item item : Requirements.all())
		{
			if (!progress.finished.contains(item.key) && kind.test(item))
			{
				items.add(item);
			}
		}
		return items;
	}

	private static JLabel heading(String text, boolean space)
	{
		JLabel label = new JLabel(text);
		label.setFont(Ui.font(Font.BOLD, 0f));
		if (space)
		{
			label.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
		}
		return label;
	}
}
