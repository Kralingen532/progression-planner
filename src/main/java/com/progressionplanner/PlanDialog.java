package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;

/**
 * The "New plan" window. Tick the skills you want a goal for; for each ticked skill choose the level and how you
 * train it (Active or AFK). "Quests", "Diaries" and "Templates" fill in the levels that one chosen quest,
 * diary or template needs.
 */
final class PlanDialog
{
	private static final String[] METHOD_NAMES = {"Active", "AFK"};
	// Skills that are usually trained AFK; only the starting choice, you can change it
	private static final Set<Skill> USUALLY_AFK = Set.of(Skill.FISHING, Skill.WOODCUTTING, Skill.MINING);

	/**
	 * What was chosen: the level and training method ("ACTIVE" or "AFK") per ticked skill.
	 */
	static final class Result
	{
		final Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
		final Map<Skill, String> methods = new EnumMap<>(Skill.class);
		// The plan's name; null when left empty
		String name;
		// The quests and diaries chosen (their keys), for the plan's checkpoints
		final List<String> sources = new ArrayList<>();
	}

	// Grid columns per skill column: Skill, Now, Goal, Method
	private static final int COLUMN_WIDTH = 4;

	private PlanDialog()
	{
	}

	/**
	 * What the window opens with (the quick start buttons in the empty Plan tab): nothing, or the Templates, Quests or
	 * Diaries choice right away.
	 */
	enum Start
	{
		NONE,
		BASE,
		TEMPLATES,
		QUESTS,
		DIARIES
	}

	static Result show(Component parent, PanelData data, SkillIconManager icons, Requirements.Progress progress,
		Requirements.Item preset)
	{
		return show(parent, data, icons, progress, preset, Start.NONE);
	}

	/**
	 * Shows the window (on the Swing thread). Null when cancelled.
	 */
	static Result show(Component parent, PanelData data, SkillIconManager icons, Requirements.Progress progress,
		Requirements.Item preset, Start start)
	{
		return show(parent, data, icons, progress, preset, start, false);
	}

	/**
	 * The same window as "Edit plan": filled in with the current plan (its skills ticked, with their levels and
	 * methods) and without the Quests, Diaries and Templates buttons. Null when cancelled.
	 */
	static Result edit(Component parent, PanelData data, SkillIconManager icons, Requirements.Progress progress)
	{
		return show(parent, data, icons, progress, null, Start.NONE, true);
	}

	private static Result show(Component parent, PanelData data, SkillIconManager icons,
		Requirements.Progress progress, Requirements.Item preset, Start start, boolean edit)
	{
		// A new plan starts empty; only the Active / AFK choice per skill of the last plan is kept
		Map<Skill, String> methods = data.plan == null || data.planComplete
			? new EnumMap<>(Skill.class) : data.plan.methods();
		String title = edit ? "Edit plan" : "New plan";

		Map<Skill, JCheckBox> ticks = new EnumMap<>(Skill.class);
		Map<Skill, JSpinner> levels = new EnumMap<>(Skill.class);
		Map<Skill, JComboBox<String>> ways = new EnumMap<>(Skill.class);

		JPanel rows = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(1, 2, 1, 2);
		c.anchor = GridBagConstraints.WEST;
		// The skills below level 99, in two columns side by side, each with its own Skill / Now / Goal / Method header
		List<Skill> shown = new ArrayList<>();
		for (Skill skill : Skill.values())
		{
			Integer xp = data.skillXp.get(skill);
			if (skill != Skill.OVERALL && xp != null && Experience.getLevelForXp(xp) < 99)
			{
				shown.add(skill);
			}
		}
		int perColumn = (shown.size() + 1) / 2;
		c.gridy = 0;
		for (int block = 0; block < 2; block++)
		{
			int x = block * COLUMN_WIDTH;
			c.insets = new Insets(1, block == 0 ? 2 : 18, 1, 2);
			c.gridx = x;
			rows.add(new JLabel("Skill"), c);
			c.insets = new Insets(1, 2, 1, 2);
			c.gridx = x + 1;
			rows.add(new JLabel("Now"), c);
			c.gridx = x + 2;
			rows.add(new JLabel("Goal"), c);
			c.gridx = x + 3;
			rows.add(new JLabel("Method"), c);
		}

		for (int i = 0; i < shown.size(); i++)
		{
			Skill skill = shown.get(i);
			int x = i < perColumn ? 0 : COLUMN_WIDTH;
			int y = 1 + (i < perColumn ? i : i - perColumn);
			int level = Experience.getLevelForXp(data.skillXp.get(skill));
			JCheckBox tick = new JCheckBox(Plan.name(skill), false);
			BufferedImage image = icons == null ? null : icons.getSkillImage(skill, true);
			// Starts at the next level (skills at 99 are not in the list)
			JSpinner spinner = new JSpinner(new SpinnerNumberModel(level + 1, level + 1, 99, 1));
			spinner.setPreferredSize(new Dimension(56, spinner.getPreferredSize().height));
			JComboBox<String> way = new JComboBox<>(METHOD_NAMES);
			String method = methods.get(skill);
			boolean afk = method != null ? Plan.AFK.equals(method) : USUALLY_AFK.contains(skill);
			way.setSelectedIndex(afk ? 1 : 0);

			spinner.setEnabled(false);
			way.setEnabled(false);
			tick.addActionListener(e ->
			{
				spinner.setEnabled(tick.isSelected());
				way.setEnabled(tick.isSelected());
			});

			c.gridy = y;
			c.gridx = x;
			c.insets = new Insets(1, x == 0 ? 2 : 18, 1, 2);
			if (image != null)
			{
				JPanel name = new JPanel(new BorderLayout(4, 0));
				name.add(new JLabel(new ImageIcon(image)), BorderLayout.WEST);
				name.add(tick, BorderLayout.CENTER);
				rows.add(name, c);
			}
			else
			{
				rows.add(tick, c);
			}
			c.insets = new Insets(1, 2, 1, 2);
			c.gridx = x + 1;
			rows.add(new JLabel(String.valueOf(level)), c);
			c.gridx = x + 2;
			rows.add(spinner, c);
			c.gridx = x + 3;
			rows.add(way, c);

			ticks.put(skill, tick);
			levels.put(skill, spinner);
			ways.put(skill, way);
		}
		if (ticks.isEmpty())
		{
			JOptionPane.showMessageDialog(parent, data.skillXp.isEmpty() ? "Log in first, so your levels are known."
				: "Every skill is level 99 already.", title,
				JOptionPane.INFORMATION_MESSAGE);
			return null;
		}

		JPanel quick = new JPanel(new GridBagLayout());
		GridBagConstraints q = new GridBagConstraints();
		q.anchor = GridBagConstraints.WEST;

		// Quests and Diaries go together: the quests and diaries ticked in both windows are the goal. Templates and
		// "Every skill to 99" are a goal on their own. Every choice unticks every skill and then ticks only the skills
		// needed, so nothing of an earlier choice, plan or "Every skill to 99" stays.
		String[] chosenName = {null};
		// The quests and the diaries ticked, in the order ticked
		List<Requirements.Item> chosenQuests = new ArrayList<>();
		List<Requirements.Item> chosenDiaries = new ArrayList<>();
		// The quests and diaries chosen, for the checkpoints
		List<String> chosenSources = new ArrayList<>();
		JLabel forWhat = new JLabel(" ");
		// The plan's name: filled in by a quest, diary or template, and free to change
		JTextField nameField = new JTextField(24);
		Consumer<String> suggestName = nameField::setText;
		Consumer<Map<Skill, Integer>> choose = needed ->
		{
			// Every skill back to the start: unticked, and its goal back to the next level (so nothing of "Every
			// skill to 99" or an earlier choice stays)
			ticks.forEach((skill, tick) ->
			{
				JSpinner spinner = levels.get(skill);
				tick.setSelected(false);
				spinner.setValue(((SpinnerNumberModel) spinner.getModel()).getMinimum());
				spinner.setEnabled(false);
				ways.get(skill).setEnabled(false);
			});
			int added = applyLevels(needed, data, ticks, levels, ways);
			suggestName.accept(chosenName[0]);
			forWhat.setText("<html><body style='width: 360px'>" + added + " skill(s) set for: " + chosenName[0]
				+ (data.questBoosts ? " (with boosts)" : "") + "</body></html>");
		};
		JButton questButton = new JButton("Quests");
		JButton diaryButton = new JButton("Diaries");
		for (JButton button : new JButton[]{questButton, diaryButton})
		{
			boolean diaries = button == diaryButton;
			button.addActionListener(e ->
			{
				List<Requirements.Item> own = diaries ? chosenDiaries : chosenQuests;
				java.util.Set<String> keys = new java.util.HashSet<>();
				own.forEach(item -> keys.add(item.key));
				List<Requirements.Item> ticked = QuestChooser.show(button, progress, keys, diaries,
					one -> Requirements.needsLevels(List.of(one), progress, data.questBoosts, data.skillXp));
				if (ticked == null)
				{
					return;
				}
				own.clear();
				own.addAll(ticked);
				List<Requirements.Item> all = new ArrayList<>(chosenQuests);
				all.addAll(chosenDiaries);
				chosenSources.clear();
				all.forEach(item -> chosenSources.add(item.key));
				if (all.isEmpty())
				{
					chosenName[0] = null;
					choose.accept(Map.of());
					forWhat.setText(" ");
					return;
				}
				chosenName[0] = names(all);
				choose.accept(Requirements.levels(all, progress, data.questBoosts));
			});
		}
		JButton templateButton = new JButton("Templates");
		// The quick start's "Base level" opens Templates with the base level chosen, once
		boolean[] baseFirst = {start == Start.BASE};
		templateButton.addActionListener(e ->
		{
			Templates.Choice choice = Templates.show(templateButton, progress, data.questBoosts,
				items -> Requirements.needsLevels(items, progress, data.questBoosts, data.skillXp), baseFirst[0]);
			baseFirst[0] = false;
			if (choice != null)
			{
				chosenQuests.clear();
				chosenDiaries.clear();
				chosenName[0] = String.join(", ", choice.names);
				chosenSources.clear();
				chosenSources.addAll(choice.sources);
				choose.accept(choice.levels);
			}
		});
		// Every skill to 99: ticks every skill that is not maxed and sets its goal to level 99 (a max cape)
		JButton all99 = new JButton("Every skill to 99");
		all99.addActionListener(e ->
		{
			chosenQuests.clear();
			chosenDiaries.clear();
			chosenSources.clear();
			suggestName.accept("Every skill to 99");
			ticks.forEach((skill, tick) ->
			{
				if (tick.isEnabled())
				{
					tick.setSelected(true);
					levels.get(skill).setEnabled(true);
					levels.get(skill).setValue(99);
					ways.get(skill).setEnabled(true);
				}
			});
			forWhat.setText(" ");
		});
		JPanel buttons = new JPanel(new GridLayout(1, 4, 6, 0));
		buttons.add(questButton);
		buttons.add(diaryButton);
		buttons.add(templateButton);
		buttons.add(all99);
		q.gridx = 0;
		q.gridy = 1;
		q.insets = new Insets(0, 0, 0, 0);
		quick.add(buttons, q);
		q.gridy = 2;
		q.insets = new Insets(2, 0, 0, 0);
		quick.add(forWhat, q);
		JPanel naming = new JPanel(new BorderLayout(6, 0));
		naming.add(new JLabel("Plan name"), BorderLayout.WEST);
		naming.add(nameField, BorderLayout.CENTER);
		q.gridy = 3;
		q.insets = new Insets(4, 0, 0, 0);
		q.fill = GridBagConstraints.HORIZONTAL;
		quick.add(naming, q);
		// Opened from "Plan levels" in the quest list or diary tab: that quest or diary is already chosen
		if (preset != null)
		{
			(preset.isDiary() ? chosenDiaries : chosenQuests).add(preset);
			chosenName[0] = preset.name();
			chosenSources.clear();
			chosenSources.add(preset.key);
			choose.accept(Requirements.levels(List.of(preset), progress, data.questBoosts));
		}

		if (edit)
		{
			// Only the skills and the name: Quests, Diaries and Templates would start a whole new goal
			for (Component part : quick.getComponents())
			{
				part.setVisible(part == naming);
			}
			nameField.setText(data.plan.name == null ? "" : data.plan.name);
			Map<Skill, Integer> wanted = data.plan.targets();
			wanted.forEach((skill, level) ->
			{
				JCheckBox tick = ticks.get(skill);
				Integer xp = data.skillXp.get(skill);
				if (tick == null || xp == null || level <= Experience.getLevelForXp(xp))
				{
					// Done already (or level 99): it stays in the plan as done
					return;
				}
				tick.setSelected(true);
				levels.get(skill).setValue(Math.min(99, level));
				levels.get(skill).setEnabled(true);
				ways.get(skill).setEnabled(true);
			});
		}

		JPanel content = new JPanel(new BorderLayout(0, 8));
		JLabel intro = new JLabel(edit
			? "<html>Change the level or the method of a skill, tick a skill to add it, or untick one to take it out."
				+ "<br>Goals you reached stay; the upcoming goals are made again from your levels now.</html>"
			: "<html>1. Tick the skills you want a goal for.<br>2. Choose the level and whether "
				+ "you train it actively or AFK.<br>The plugin cuts it into small goals: one active goal and one AFK goal "
				+ "at a time, the rest comes after.</html>");
		JPanel top = new JPanel(new BorderLayout(0, 6));
		top.add(intro, BorderLayout.NORTH);
		top.add(quick, BorderLayout.SOUTH);
		content.add(top, BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(rows);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		// Wide enough for both columns, and tall enough for all skills on most screens
		Dimension size = rows.getPreferredSize();
		scroll.setPreferredSize(new Dimension(size.width + 20, Math.min(size.height + 8, 460)));
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		content.add(scroll, BorderLayout.CENTER);

		// Quick start: open the chosen list as soon as the window is there
		JButton first = start == Start.TEMPLATES || start == Start.BASE ? templateButton : start == Start.QUESTS ? questButton
			: start == Start.DIARIES ? diaryButton : null;
		if (first != null && preset == null)
		{
			javax.swing.SwingUtilities.invokeLater(first::doClick);
		}
		while (true)
		{
			int answer = JOptionPane.showConfirmDialog(parent, content, title, JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE);
			if (answer != JOptionPane.OK_OPTION)
			{
				return null;
			}
			Result result = new Result();
			for (Map.Entry<Skill, JCheckBox> entry : ticks.entrySet())
			{
				if (entry.getValue().isSelected())
				{
					Skill skill = entry.getKey();
					result.targets.put(skill, (Integer) levels.get(skill).getValue());
					result.methods.put(skill, ways.get(skill).getSelectedIndex() == 1 ? Plan.AFK : Plan.ACTIVE);
				}
			}
			result.name = nameField.getText().isBlank() ? null : DataStore.cleanName(nameField.getText());
			result.sources.addAll(chosenSources);
			if (!result.targets.isEmpty())
			{
				return result;
			}
			JOptionPane.showMessageDialog(parent, "Tick at least one skill.", title, JOptionPane.INFORMATION_MESSAGE);
		}
	}

	/**
	 * Ticks every skill below its needed level and sets its goal to at least that level. Returns how many skills.
	 */
	private static int applyLevels(Map<Skill, Integer> needed, PanelData data, Map<Skill, JCheckBox> ticks,
		Map<Skill, JSpinner> levels, Map<Skill, JComboBox<String>> ways)
	{
		int added = 0;
		for (Map.Entry<Skill, Integer> entry : needed.entrySet())
		{
			Skill skill = entry.getKey();
			JCheckBox tick = ticks.get(skill);
			Integer xp = data.skillXp.get(skill);
			if (tick == null || xp == null || entry.getValue() <= Experience.getLevelForXp(xp))
			{
				continue;
			}
			JSpinner spinner = levels.get(skill);
			int level = Math.min(99, entry.getValue());
			if (tick.isSelected())
			{
				level = Math.max(level, (Integer) spinner.getValue());
			}
			tick.setSelected(true);
			spinner.setValue(level);
			spinner.setEnabled(true);
			ways.get(skill).setEnabled(true);
			added++;
		}
		return added;
	}

	/**
	 * The name for quests and diaries chosen together: "Regicide", "Regicide, Lunar Diplomacy", or with more than two
	 * "Regicide, Lunar Diplomacy + 2 more".
	 */
	static String names(List<Requirements.Item> items)
	{
		List<String> names = new ArrayList<>();
		for (Requirements.Item item : items)
		{
			names.add(item.name());
		}
		if (names.size() <= 2)
		{
			return String.join(", ", names);
		}
		return names.get(0) + ", " + names.get(1) + " + " + (names.size() - 2) + " more";
	}
}
