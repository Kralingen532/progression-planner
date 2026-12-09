package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import net.runelite.api.Experience;
import net.runelite.client.game.SkillIconManager;

/**
 * The History tab: your plans per year, newest first, each with when it ran, the goals reached in it and the levels
 * they gained; click a plan to see its goals. The plan you are working on now is at the top. Goals reached before
 * plans were kept are under "Earlier goals". A total at the bottom.
 */
final class HistoryView
{
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
	// Goals shown under an opened plan before "+ N more"
	private static final int GOALS_SHOWN = 3;

	private final ProgressionPlannerPlugin plugin;
	private final SkillIconManager icons;
	// Plans opened (by their start time) and plans showing all their goals; until the panel is closed
	private final Set<Long> opened = new HashSet<>();
	private final Set<Long> showAll = new HashSet<>();
	private final Set<Long> closed = new HashSet<>();
	private Runnable rebuild = () ->
	{
	};

	HistoryView(ProgressionPlannerPlugin plugin, SkillIconManager icons)
	{
		this.plugin = plugin;
		this.icons = icons;
	}

	/**
	 * Called after a plan was opened or closed, to show it at once.
	 */
	void setRebuild(Runnable rebuild)
	{
		this.rebuild = rebuild;
	}

	/**
	 * One plan in the list: a past plan, the current one, or the goals from before plans were kept.
	 */
	static final class Entry
	{
		final String name;
		final long start;
		final long end;
		// "completed", "in progress", "replaced", "cleared" or "" (earlier goals)
		final String outcome;
		final boolean current;
		final PlanRecord record;
		final List<Goal> goals = new ArrayList<>();
		int goalCount;
		int levels;

		Entry(String name, long start, long end, String outcome, boolean current, PlanRecord record)
		{
			this.name = name;
			this.start = start;
			this.end = end;
			this.outcome = outcome;
			this.current = current;
			this.record = record;
		}
	}

	/**
	 * Every plan with its goals, newest first: the current plan, the plans that are over, and the earlier goals.
	 */
	static List<Entry> entries(PanelData data)
	{
		List<Goal> reached = data.goals(Goal.Status.COMPLETED);
		reached.sort(Comparator.comparingLong((Goal goal) -> goal.completedAt).reversed());
		List<Entry> entries = new ArrayList<>();
		Set<String> placed = new HashSet<>();

		if (data.plan != null && data.plan.createdAt > 0)
		{
			long end = data.planComplete && data.plan.completedAt > 0 ? data.plan.completedAt : Long.MAX_VALUE;
			long start = data.plan.createdAt;
			if (!data.history.isEmpty())
			{
				start = Math.max(start, data.history.get(data.history.size() - 1).endedAt + 1);
			}
			Entry entry = new Entry(data.plan.displayName(), start, end,
				data.planComplete ? "completed" : "in progress", true, null);
			for (Goal goal : reached)
			{
				if (goal.completedAt >= entry.start && goal.completedAt <= end && placed.add(goal.id))
				{
					entry.goals.add(goal);
					entry.levels += levels(goal);
				}
			}
			entry.goalCount = entry.goals.size();
			entries.add(entry);
		}
		for (int i = data.history.size() - 1; i >= 0; i--)
		{
			PlanRecord record = data.history.get(i);
			Entry entry = new Entry(record.displayName(), record.startedAt, record.endedAt,
				record.completed() ? "completed" : PlanRecord.CLEARED.equals(record.outcome) ? "cleared" : "replaced",
				false, record);
			for (Goal goal : reached)
			{
				if (record.contains(goal.completedAt) && placed.add(goal.id))
				{
					entry.goals.add(goal);
				}
			}
			// The numbers kept with the plan: old goals may have been trimmed from the goal history
			entry.goalCount = Math.max(record.goals, entry.goals.size());
			entry.levels = record.levels;
			entries.add(entry);
		}
		List<Goal> earlier = new ArrayList<>();
		for (Goal goal : reached)
		{
			if (!placed.contains(goal.id))
			{
				earlier.add(goal);
			}
		}
		if (!earlier.isEmpty())
		{
			Entry entry = new Entry("Earlier goals", earlier.get(earlier.size() - 1).completedAt,
				earlier.get(0).completedAt, "", false, null);
			entry.goals.addAll(earlier);
			for (Goal goal : earlier)
			{
				entry.levels += levels(goal);
			}
			entry.goalCount = earlier.size();
			entries.add(entry);
		}
		// Newest first, by when each ended (the current plan first)
		entries.sort(Comparator.comparingLong((Entry entry) -> entry.end).reversed());
		return entries;
	}

	private static int levels(Goal goal)
	{
		return Math.max(0, Experience.getLevelForXp(goal.targetXp) - Experience.getLevelForXp(goal.startXp));
	}

	JComponent build(PanelData data)
	{
		JPanel list = Ui.column();
		List<Entry> entries = entries(data);
		if (entries.isEmpty())
		{
			list.add(Ui.card(Ui.note("Plans you finish or replace show up here, with the goals you reached in them.")));
			return list;
		}
		int year = Integer.MIN_VALUE;
		int plans = 0;
		int goals = 0;
		int levels = 0;
		for (Entry entry : entries)
		{
			int entryYear = date(entry.end == Long.MAX_VALUE ? System.currentTimeMillis() : entry.end).getYear();
			if (entryYear != year)
			{
				year = entryYear;
				Ui.addSection(list, Ui.header(String.valueOf(year)));
			}
			list.add(entryCard(entry));
			if (!entry.outcome.isEmpty())
			{
				plans++;
			}
			goals += entry.goalCount;
			levels += entry.levels;
		}
		Ui.addSection(list, Ui.header("Total"));
		list.add(Ui.card(Ui.label(plans + (plans == 1 ? " plan" : " plans") + Ui.DOT + goals
			+ (goals == 1 ? " goal" : " goals") + Ui.DOT + "+" + levels + " levels", Font.PLAIN, -1f, Color.WHITE,
			SwingConstants.LEFT)));
		return list;
	}

	/**
	 * A plan: an arrow, its name and outcome, when it ran with its goals and levels; opened, its goals.
	 */
	private JPanel entryCard(Entry entry)
	{
		long key = entry.start;
		// The current plan is open until you close it; the others are closed until you open them
		boolean open = entry.current ? !closed.contains(key) : opened.contains(key);
		JPanel card = Ui.card();
		if (entry.outcome.equals("completed"))
		{
			card.setBackground(Ui.COMPLETED);
		}

		JPanel top = new JPanel(new BorderLayout(4, 0));
		top.setOpaque(false);
		// The same fold arrows as the Plan tab, in a font that has them
		top.add(Ui.symbol(open ? "\u25BC" : "\u25B6", -3f, Ui.DIM), BorderLayout.WEST);
		JLabel name = Ui.plainLabel(entry.name, Font.BOLD, -0.5f, entry.outcome.equals("replaced")
			|| entry.outcome.equals("cleared") ? Ui.DIM : Color.WHITE, SwingConstants.LEFT);
		top.add(name, BorderLayout.CENTER);
		top.add(outcome(entry), BorderLayout.EAST);
		card.add(top);
		String when = entry.outcome.isEmpty() ? "" : day(entry.start) + Ui.DASH
			+ (entry.end == Long.MAX_VALUE ? "now" : day(entry.end)) + Ui.DOT;
		card.add(Ui.label(when + entry.goalCount + (entry.goalCount == 1 ? " goal" : " goals")
			+ (entry.levels > 0 ? ", +" + entry.levels + " levels" : ""), Font.PLAIN, -1.5f, Ui.DIM,
			SwingConstants.LEFT));

		if (open)
		{
			boolean all = showAll.contains(key);
			int shown = all ? entry.goals.size() : Math.min(GOALS_SHOWN, entry.goals.size());
			for (int i = 0; i < shown; i++)
			{
				card.add(goalRow(entry.goals.get(i), card));
			}
			if (entry.goals.size() > GOALS_SHOWN)
			{
				JLabel more = Ui.label(all ? "Show less" : "+ " + (entry.goals.size() - GOALS_SHOWN) + " more",
					Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT);
				more.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
				more.addMouseListener(click(() ->
				{
					if (!showAll.remove(key))
					{
						showAll.add(key);
					}
				}));
				card.add(more);
			}
		}

		top.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		top.setToolTipText(open ? "Click to hide its goals" : "Click to see its goals");
		MouseAdapter toggle = click(() ->
		{
			if (entry.current)
			{
				if (!closed.remove(key))
				{
					closed.add(key);
				}
			}
			else if (!opened.remove(key))
			{
				opened.add(key);
			}
		});
		top.addMouseListener(toggle);
		for (java.awt.Component child : top.getComponents())
		{
			child.addMouseListener(toggle);
		}
		if (entry.record != null)
		{
			Ui.attachPopupDeep(top, () ->
			{
				JPopupMenu menu = new JPopupMenu();
				menu.add(item("Delete from history", "Delete this plan and the goals reached in it", () ->
				{
					if (Ui.confirmDelete(card, entry.name + " and its goals"))
					{
						plugin.removePlanFromHistory(entry.record.startedAt, entry.record.endedAt);
					}
				}));
				menu.add(clearHistoryItem(card));
				return menu;
			});
		}
		return card;
	}

	private static JComponent outcome(Entry entry)
	{
		switch (entry.outcome)
		{
			case "completed":
				return Ui.symbol("\u2714", -1f, Ui.GREEN);
			case "in progress":
				return Ui.label("in progress", Font.PLAIN, -1.5f, Ui.ORANGE, SwingConstants.RIGHT);
			default:
				return Ui.label(entry.outcome, Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.RIGHT);
		}
	}

	/**
	 * A goal reached: the skill icon, "Magic 60 → 62" and the day. Right-click to delete it from the history.
	 */
	private JPanel goalRow(Goal goal, JComponent anchor)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
		JLabel icon = Ui.iconLabel();
		Ui.setSkillIcon(icon, icons, goal.skill);
		row.add(icon, BorderLayout.WEST);
		row.add(Ui.label(GoalCard.title(goal), Font.PLAIN, -1.5f, Color.WHITE, SwingConstants.LEFT),
			BorderLayout.CENTER);
		row.add(Ui.label(goal.completedAt > 0 ? day(goal.completedAt) : "", Font.PLAIN, -1.5f, Ui.DIM,
			SwingConstants.RIGHT), BorderLayout.EAST);
		Ui.attachPopupDeep(row, () ->
		{
			JPopupMenu menu = new JPopupMenu();
			menu.add(item("Delete from history", null, () -> plugin.removeGoal(goal.id)));
			menu.add(clearHistoryItem(anchor));
			return menu;
		});
		return row;
	}

	private JMenuItem clearHistoryItem(JComponent anchor)
	{
		return item("Clear history", "Delete every plan and goal in the history", () ->
		{
			if (Ui.confirmDelete(anchor, "the whole history"))
			{
				plugin.clearHistory();
			}
		});
	}

	private MouseAdapter click(Runnable change)
	{
		return new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					change.run();
					rebuild.run();
				}
			}
		};
	}

	private static JMenuItem item(String text, String tooltip, Runnable action)
	{
		JMenuItem item = new JMenuItem(text);
		if (tooltip != null)
		{
			item.setToolTipText(tooltip);
		}
		item.addActionListener(e -> action.run());
		return item;
	}

	private static LocalDate date(long millis)
	{
		return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
	}

	static String day(long millis)
	{
		return DAY.format(date(millis));
	}
}
