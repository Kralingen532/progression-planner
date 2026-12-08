package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;

/**
 * The Plan tab: the current goals (one Active, one AFK), the upcoming goals per training method, and the
 * completed goals. Pause, resume, reset, the canvas and replace are in the right-click menu of each goal card.
 */
final class GoalsView
{
	private static final Color GOLD = new Color(0xFFD24A);
	private static final Border ROW_BORDER = BorderFactory.createEmptyBorder(5, 5, 5, 5);
	// The parts of the Plan tab that can be folded away (their names are saved)
	static final String PROGRESS = "progress";
	static final String SKILLS = "skills";
	static final String UPCOMING = "upcoming";

	private final ProgressionPlannerPlugin plugin;
	private final SkillIconManager icons;
	// The part of the Plan tab that changes while you train (current goals, plan progress, skills in your plan,
	// upcoming goals), built again on its own; null before the first build
	private JPanel liveSection;
	// True while an upcoming goal is being dragged: the panel waits with building again until it is dropped
	private boolean dragging;
	// Called after a drag ends, to show what changed in the meantime
	private Runnable afterDrag = () ->
	{
	};
	// The methods whose upcoming goals are all shown ("Show more" clicked); until the panel is closed
	private final Set<String> showAllUpcoming = new HashSet<>();
	// The data of the last build, to show more or fewer upcoming goals at once
	private PanelData lastData;

	GoalsView(ProgressionPlannerPlugin plugin, SkillIconManager icons)
	{
		this.plugin = plugin;
		this.icons = icons;
	}

	JComponent build(PanelData data)
	{
		JPanel list = Ui.column();
		if (data.plan != null)
		{
			list.add(planName(data));
		}
		liveSection = Ui.column();
		list.add(liveSection);
		buildLive(liveSection, data);

		// ---- Completed goals, newest first
		List<Goal> history = data.goals(Goal.Status.COMPLETED);
		if (data.showCompleted && !history.isEmpty())
		{
			history.sort(Comparator.comparingLong((Goal goal) -> goal.completedAt).reversed());
			Ui.addSection(list, historyHeader("Completed (" + history.size() + ")", data.historyCollapsed, list));
			if (!data.historyCollapsed)
			{
				for (Goal goal : history)
				{
					JPanel card = GoalCard.create(goal, data, icons);
					Ui.attachPopupDeep(card, () -> historyMenu(goal, card));
					list.add(card);
				}
			}
		}
		return list;
	}

	boolean dragging()
	{
		return dragging;
	}

	void setAfterDrag(Runnable afterDrag)
	{
		this.afterDrag = afterDrag;
	}

	/**
	 * Builds only the part of the Plan tab that changes while you train again, with the latest numbers (called when
	 * nothing but the numbers changed); the completed goals stay as they are. False when there is no such part yet.
	 */
	boolean refreshLive(PanelData data)
	{
		JPanel live = liveSection;
		if (live == null)
		{
			return false;
		}
		live.removeAll();
		buildLive(live, data);
		live.revalidate();
		live.repaint();
		return true;
	}

	/**
	 * The part that changes while you train: the current goals, plan progress, skills in your plan and the upcoming
	 * goals (they show the XP you have now).
	 */
	private void buildLive(JPanel list, PanelData data)
	{
		lastData = data;
		// ---- Current goals: one active and one AFK goal
		List<Goal> active = data.activeGoals();
		if (data.planComplete)
		{
			Ui.addSection(list, celebration());
		}
		else if (!active.isEmpty())
		{
			Ui.addSection(list, Ui.header(active.size() == 1 ? "Current goal" : "Current goals"));
		}
		else if (data.plan == null)
		{
			// Without a plan there are no goals: only a hint to make one
			list.add(Ui.card(Ui.note("Make a plan to see your goals here. Use the New plan button below.")));
		}
		for (Goal goal : active)
		{
			JPanel card = GoalCard.create(goal, data, icons);
			Ui.attachPopupDeep(card, () -> goalMenu(goal, data));
			list.add(card);
		}

		// ---- Plan progress and the skills of the plan; each can be turned off in the settings
		boolean planOpen = data.plan != null && !data.planComplete;
		if (planOpen && data.showPlanProgress)
		{
			Ui.addSection(list, foldHeader(PROGRESS, "Plan progress", data));
			if (!data.collapsed.contains(PROGRESS))
			{
				list.add(planSummary(data));
			}
		}
		if (planOpen && data.showSkillOverview && !data.plan.targets().isEmpty())
		{
			Ui.addSection(list, foldHeader(SKILLS, "Skills in your plan", data));
			if (!data.collapsed.contains(SKILLS))
			{
				list.add(skillOverview(data));
			}
		}

		// ---- Upcoming: the next goals, which start when the current one of their method is reached
		if (planOpen && data.showUpcoming && !data.upcoming.isEmpty())
		{
			Ui.addSection(list, foldHeader(UPCOMING, "Upcoming goals", data));
			if (data.collapsed.contains(UPCOMING))
			{
				return;
			}
			boolean first = true;
			for (String method : Plan.METHODS)
			{
				if (addUpcoming(list, data, method, first))
				{
					first = false;
				}
			}
		}
	}

	/**
	 * The "New plan" window (button at the bottom of the panel).
	 */
	void openPlanDialog(Component parent, PanelData data)
	{
		// First read which quests and diaries are done, for "Quests" and "Diaries" in the window
		plugin.loadProgress(progress -> openPlanDialog(parent, data, progress, null));
	}

	/**
	 * The New plan window with a quest or diary already chosen (preset), or none (null).
	 */
	void openPlanDialog(Component parent, PanelData data, Requirements.Progress progress, Requirements.Item preset)
	{
		PlanDialog.Result result = PlanDialog.show(parent, data, icons, progress, preset);
		if (result != null)
		{
			plugin.setPlan(result.targets, result.methods, result.name);
		}
	}

	/**
	 * The plan's name at the top of the Plan tab, under a "Current plan" header. Right-click to rename it.
	 */
	private JPanel planName(PanelData data)
	{
		JPanel card = Ui.card(Ui.plainLabel(data.plan.displayName(), Font.BOLD, 0f, ColorScheme.BRAND_ORANGE,
			SwingConstants.CENTER));
		card.setToolTipText("Right-click to rename your plan");
		Ui.attachPopupDeep(card, () ->
		{
			JPopupMenu menu = new JPopupMenu();
			menu.add(item("Rename plan", null, () ->
			{
				String name = Ui.askName(card, "Rename plan", data.plan.name);
				if (name != null)
				{
					plugin.renamePlan(name);
				}
			}));
			return menu;
		});
		JPanel section = Ui.column();
		section.add(Ui.header("Current plan"));
		section.add(card);
		// The same space as between the other parts of the tab
		JPanel space = new JPanel();
		space.setOpaque(false);
		space.setPreferredSize(new Dimension(0, 6));
		section.add(space);
		return section;
	}

	static String methodName(String method)
	{
		return Plan.AFK.equals(method) ? "AFK" : "Active";
	}

	/**
	 * Shown when every goal of the plan is reached.
	 */
	private JPanel celebration()
	{
		JPanel card = Ui.card();
		card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GOLD),
			BorderFactory.createEmptyBorder(10, 8, 10, 8)));
		card.add(Ui.label("Congratulations!", Font.BOLD, 3f, GOLD, SwingConstants.CENTER));
		card.add(Ui.label("You reached all your goals.", Font.BOLD, 0f, Color.WHITE, SwingConstants.CENTER));
		card.add(Ui.note("Well done! Choose New plan below to make your next plan."));
		return card;
	}

	// ------------------------------------------------------------------ time estimates

	/**
	 * Every skill of the plan: the level wanted, and a bar of how much of its XP is done.
	 */
	private JPanel skillOverview(PanelData data)
	{
		JPanel card = Ui.card();
		for (Map.Entry<Skill, Integer> entry : data.plan.targets().entrySet())
		{
			Skill skill = entry.getKey();
			Integer start = data.plan.start.get(skill.name());
			int startXp = Experience.getXpForLevel(start == null ? 1 : start);
			int targetXp = Experience.getXpForLevel(entry.getValue());
			int now = Math.max(startXp, data.skillXp.getOrDefault(skill, startXp));
			double done = targetXp <= startXp ? 1 : Math.min(1, (now - startXp) / (double) (targetXp - startXp));

			JPanel row = new JPanel(new BorderLayout(6, 0));
			row.setOpaque(false);
			JLabel icon = Ui.iconLabel();
			Ui.setSkillIcon(icon, icons, skill);
			row.add(icon, BorderLayout.WEST);

			JPanel text = new JPanel(new BorderLayout(4, 0));
			text.setOpaque(false);
			text.add(Ui.label(Plan.name(skill) + "  " + entry.getValue(), Font.PLAIN,
				-1f, Color.WHITE, SwingConstants.LEFT), BorderLayout.CENTER);
			text.add(Ui.label(done >= 1 ? "Done" : (int) Math.floor(done * 100) + "%", Font.PLAIN, -1.5f,
				done >= 1 ? Ui.GREEN : Ui.DIM, SwingConstants.RIGHT), BorderLayout.EAST);
			text.add(new SkillBar(done, GoalCard.barColor(skill)), BorderLayout.SOUTH);
			row.add(text, BorderLayout.CENTER);
			card.add(row);
		}
		return card;
	}

	/**
	 * A thin bar in the skill's colour.
	 */
	private static final class SkillBar extends JComponent
	{
		private final double done;
		private final Color color;

		SkillBar(double done, Color color)
		{
			this.done = done;
			this.color = color;
			setPreferredSize(new Dimension(10, 5));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(GoalCard.BAR_BACK);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(color);
			g.fillRect(0, 0, (int) Math.round(getWidth() * done), getHeight());
		}
	}

	/**
	 * How far the whole plan is (share of its XP gained) and about how long the rest takes at your usual XP per
	 * hour. Skills without a known rate yet are named, and their time is not in the total.
	 */
	private static JPanel planSummary(PanelData data)
	{
		long total = 0;
		long left = 0;
		double hours = 0;
		int measured = 0;
		List<String> unknown = new ArrayList<>();
		for (Map.Entry<Skill, Integer> entry : data.plan.targets().entrySet())
		{
			Skill skill = entry.getKey();
			Integer start = data.plan.start.get(skill.name());
			int targetXp = Experience.getXpForLevel(entry.getValue());
			int startXp = Experience.getXpForLevel(start == null ? 1 : start);
			int now = data.skillXp.getOrDefault(skill, startXp);
			long skillLeft = Math.max(0, targetXp - (long) Math.max(now, startXp));
			total += Math.max(0, targetXp - startXp);
			left += skillLeft;
			if (skillLeft > 0)
			{
				double rate = data.rate(skill);
				if (rate > 0)
				{
					hours += skillLeft / rate;
					measured++;
				}
				else
				{
					unknown.add(Plan.name(skill));
				}
			}
		}
		int percent = total <= 0 ? 100 : (int) Math.floor((total - left) * 100.0 / total);
		JPanel card = Ui.card(Ui.label(percent + "% done", Font.BOLD, -1f, Color.WHITE,
			SwingConstants.LEFT));
		// Only what is known: the time of the skills with an XP/hr, and which skills are not measured yet
		if (hours > 0)
		{
			String time = "About " + duration(hours);
			card.add(Ui.label(unknown.isEmpty() ? time + " left"
				: time + " for " + measured + " of " + (measured + unknown.size()) + " skills",
				Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT));
		}
		if (!unknown.isEmpty())
		{
			card.add(Ui.note("Not measured yet: " + String.join(", ", unknown)
				+ ". Train them a while for a time estimate."));
		}
		return card;
	}

	/**
	 * A rough time, so the estimate does not change all the time: whole days from a day up ("7 days"), whole hours
	 * from an hour up ("5 hours"), and steps of 5 minutes below that ("35 min").
	 */
	static String duration(double hours)
	{
		long minutes = Math.max(0, Math.round(hours * 60));
		if (minutes < 60)
		{
			long rounded = Math.max(5, Math.round(minutes / 5.0) * 5);
			if (rounded < 60)
			{
				return rounded + " min";
			}
		}
		long wholeHours = Math.max(1, Math.round(hours));
		if (wholeHours < 24)
		{
			return wholeHours + (wholeHours == 1 ? " hour" : " hours");
		}
		long days = Math.max(1, Math.round(hours / 24));
		return days + (days == 1 ? " day" : " days");
	}

	// ------------------------------------------------------------------ upcoming goals

	/**
	 * The upcoming goals of one method under a small heading. Only the next goal of each skill is shown; the one
	 * after it shows once this one has started. Drag a goal up or down to change the order. False when the method
	 * has no upcoming goals.
	 */
	private boolean addUpcoming(JPanel list, PanelData data, String method, boolean first)
	{
		List<Plan.Step> steps = new ArrayList<>();
		Set<String> skills = new HashSet<>();
		for (Plan.Step step : data.upcoming)
		{
			if (method.equals(step.method) && skills.add(step.skill))
			{
				steps.add(step);
			}
		}
		if (steps.isEmpty())
		{
			return false;
		}
		// Space between the Active and the AFK list, not right under "Upcoming goals"
		if (first)
		{
			list.add(groupHeader(methodName(method)));
		}
		else
		{
			Ui.addSection(list, groupHeader(methodName(method)));
		}
		// The first few of each method; the rest behind "Show more"
		int shown = Math.max(1, data.upcomingShown);
		int hidden = showAllUpcoming.contains(method) ? 0 : Math.max(0, steps.size() - shown);
		if (hidden > 0)
		{
			steps = new ArrayList<>(steps.subList(0, shown));
		}
		List<JPanel> rows = new ArrayList<>();
		for (Plan.Step step : steps)
		{
			JPanel row = upcomingRow(step, data);
			rows.add(row);
			list.add(row);
		}
		if (hidden > 0 || showAllUpcoming.contains(method) && steps.size() > shown)
		{
			list.add(moreRow(method, hidden, data));
		}
		if (rows.size() > 1)
		{
			DragToMove drag = new DragToMove(list, rows, steps);
			for (JPanel row : rows)
			{
				drag.attach(row);
			}
		}
		return true;
	}

	/**
	 * One upcoming goal, like the Goal Planner plugin: icon, "Attack" and "Lv 41 / 43", the XP now and needed,
	 * and what is left.
	 */
	private JPanel upcomingRow(Plan.Step step, PanelData data)
	{
		Skill skill = step.skill();
		String name = skill == null ? step.skill : Plan.name(skill);
		int now = skill == null ? 0 : data.skillXp.getOrDefault(skill, 0);
		int target = Experience.getXpForLevel(step.to);

		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(Ui.CARD);
		row.setBorder(ROW_BORDER);
		row.setToolTipText("Drag up or down to change the order; right-click to switch it to "
			+ methodName(Plan.AFK.equals(step.method) ? Plan.ACTIVE : Plan.AFK));

		JLabel icon = Ui.iconLabel();
		Ui.setSkillIcon(icon, icons, skill);
		row.add(icon, BorderLayout.WEST);

		row.add(Ui.rows(
			Ui.label(name, Font.BOLD, -1f, Color.WHITE, SwingConstants.LEFT),
			Ui.label("Lv " + step.from + " / " + step.to, Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT)),
			BorderLayout.CENTER);

		row.add(Ui.rows(
			Ui.label(Ui.shortNumber(now) + " / " + Ui.shortNumber(target) + " xp", Font.PLAIN, -1.5f, Color.WHITE,
				SwingConstants.RIGHT),
			Ui.label(Ui.shortNumber(Math.max(0, target - now)) + " xp left", Font.PLAIN, -1.5f, Ui.DIM,
				SwingConstants.RIGHT)), BorderLayout.EAST);
		if (skill != null)
		{
			Ui.attachPopupDeep(row, () ->
			{
				JPopupMenu menu = new JPopupMenu();
				menu.add(switchItem(skill, step.method));
				return menu;
			});
		}
		return row;
	}

	/**
	 * Click, hold and drag an upcoming goal to another place in its list. While dragging, an orange line shows where
	 * it will go; letting go moves it there.
	 */
	private final class DragToMove extends MouseAdapter
	{
		private final Border above = BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(2, 0, 0, 0, Ui.ORANGE), BorderFactory.createEmptyBorder(3, 5, 5, 5));
		private final Border below = BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 2, 0, Ui.ORANGE), BorderFactory.createEmptyBorder(5, 5, 3, 5));

		private final JPanel list;
		private final List<JPanel> rows;
		private final List<Plan.Step> steps;
		private int source = -1;
		private int target = -1;

		DragToMove(JPanel list, List<JPanel> rows, List<Plan.Step> steps)
		{
			this.list = list;
			this.rows = rows;
			this.steps = steps;
		}

		/**
		 * Listens on the row and everything inside it, so dragging works wherever you grab it.
		 */
		void attach(JComponent component)
		{
			component.addMouseListener(this);
			component.addMouseMotionListener(this);
			for (Component child : component.getComponents())
			{
				if (child instanceof JComponent)
				{
					attach((JComponent) child);
				}
			}
		}

		@Override
		public void mousePressed(MouseEvent e)
		{
			if (!SwingUtilities.isLeftMouseButton(e))
			{
				return;
			}
			source = rowAt(e);
			target = source;
			if (source >= 0)
			{
				dragging = true;
				rows.get(source).setBackground(Ui.BORDER);
				list.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
			}
		}

		@Override
		public void mouseDragged(MouseEvent e)
		{
			if (source < 0)
			{
				return;
			}
			int now = rowAt(e);
			if (now < 0 || now == target)
			{
				return;
			}
			if (target >= 0 && target != source)
			{
				rows.get(target).setBorder(ROW_BORDER);
			}
			target = now;
			if (target != source)
			{
				rows.get(target).setBorder(target < source ? above : below);
			}
		}

		@Override
		public void mouseReleased(MouseEvent e)
		{
			if (source < 0)
			{
				return;
			}
			int from = source;
			int to = target;
			source = -1;
			target = -1;
			dragging = false;
			for (JPanel row : rows)
			{
				row.setBorder(ROW_BORDER);
				row.setBackground(Ui.CARD);
			}
			list.setCursor(Cursor.getDefaultCursor());
			if (to >= 0 && to != from)
			{
				plugin.moveStep(steps.get(from), steps.get(to));
			}
			afterDrag.run();
		}

		/**
		 * The row under the mouse; above the first row the first, below the last row the last.
		 */
		private int rowAt(MouseEvent e)
		{
			int y = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), list).y;
			if (y < rows.get(0).getY())
			{
				return 0;
			}
			for (int i = 0; i < rows.size(); i++)
			{
				JPanel row = rows.get(i);
				if (y < row.getY() + row.getHeight())
				{
					return i;
				}
			}
			return rows.size() - 1;
		}
	}

	/**
	 * Small framed heading above the Active and AFK lists.
	 */
	private static JLabel groupHeader(String text)
	{
		JLabel label = Ui.label(text, Font.BOLD, -1f, Color.WHITE, SwingConstants.LEFT);
		label.setOpaque(true);
		label.setBackground(Ui.CARD);
		label.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Ui.BORDER),
			BorderFactory.createEmptyBorder(3, 6, 3, 6)));
		return label;
	}

	// ------------------------------------------------------------------ menus

	/**
	 * Right-click on an open goal: pause or resume its skill's tracker, reset its XP per hour, put it on the game
	 * screen, or replace it with an upcoming goal of the same method (that goal starts now, this one takes its place).
	 */
	private JPopupMenu goalMenu(Goal goal, PanelData data)
	{
		JPopupMenu menu = new JPopupMenu();
		if (data.session(goal).paused(data.now, data.pauseMillis))
		{
			menu.add(item("Resume", "Start this skill's XP tracker again", () -> plugin.setSkillPaused(goal.skill, false)));
		}
		else
		{
			menu.add(item("Pause", "Pause this skill's XP tracker until you gain XP again",
				() -> plugin.setSkillPaused(goal.skill, true)));
		}
		menu.add(item("Reset /hr", "Start this skill's XP per hour over", () -> plugin.resetSkillRate(goal.skill)));
		menu.add(item(data.canvas.contains(goal.skill) ? "Remove from canvas" : "Add to canvas",
			"Show this goal on the game screen (until you log out)", () -> plugin.toggleCanvas(goal.skill)));

		JMenu replace = new JMenu("Replace with");
		Set<String> seen = new HashSet<>();
		for (Plan.Step step : data.upcoming)
		{
			if (!step.method.equals(goal.method) || goal.skill.name().equals(step.skill) || !seen.add(step.skill))
			{
				continue;
			}
			Skill skill = step.skill();
			String name = (skill == null ? step.skill : Plan.name(skill)) + " " + step.from + " " + Ui.ARROW + " " + step.to;
			replace.add(item(name, null, () -> plugin.replaceGoal(goal.id, step)));
		}
		replace.setEnabled(replace.getItemCount() > 0);
		menu.add(replace);
		menu.add(switchItem(goal.skill, goal.method));
		return menu;
	}

	/**
	 * "Switch to AFK" or "Switch to Active": trains the skill the other way from now on, with all its goals.
	 */
	private JMenuItem switchItem(Skill skill, String method)
	{
		String other = Plan.AFK.equals(method) ? Plan.ACTIVE : Plan.AFK;
		return item("Switch to " + methodName(other), "Train " + (skill == null ? "this skill" : Plan.name(skill))
			+ " " + methodName(other) + " from now on, with all its goals", () -> plugin.switchMethod(skill, other));
	}

	private JPopupMenu historyMenu(Goal goal, JComponent anchor)
	{
		JPopupMenu menu = new JPopupMenu();
		menu.add(item("Delete from history", null, () -> plugin.removeGoal(goal.id)));
		menu.add(clearHistoryItem(anchor));
		return menu;
	}

	private JMenuItem clearHistoryItem(JComponent anchor)
	{
		return item("Clear history", "Delete all completed goals", () ->
		{
			if (Ui.confirmDelete(anchor, "the whole history"))
			{
				plugin.clearHistory();
			}
		});
	}

	/**
	 * The heading of the completed goals: click to hide or show them, right-click to clear them.
	 */
	private JPanel historyHeader(String title, boolean collapsed, JComponent anchor)
	{
		JPanel header = foldingHeader(title, collapsed, () -> plugin.setHistoryCollapsed(!collapsed));
		header.setToolTipText("Click to hide or show, right-click to clear");
		Ui.attachPopupDeep(header, () ->
		{
			JPopupMenu menu = new JPopupMenu();
			menu.add(clearHistoryItem(anchor));
			return menu;
		});
		return header;
	}

	/**
	 * A header that folds its part of the Plan tab away when clicked, and opens it again (remembered).
	 */
	private JPanel foldHeader(String part, String title, PanelData data)
	{
		boolean collapsed = data.collapsed.contains(part);
		JPanel header = foldingHeader(title, collapsed, () -> plugin.setCollapsed(part, !collapsed));
		header.setToolTipText("Click to hide or show");
		return header;
	}

	private static JPanel foldingHeader(String title, boolean collapsed, Runnable toggle)
	{
		JPanel header = new JPanel(new BorderLayout(4, 0));
		header.setBackground(Ui.CARD);
		header.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(Ui.BORDER),
			BorderFactory.createEmptyBorder(3, 6, 3, 6)));
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

		JLabel arrow = Ui.symbol(collapsed ? "\u25B6" : "\u25BC", -3f, Ui.DIM);
		arrow.setPreferredSize(new Dimension(14, 16));
		header.add(arrow, BorderLayout.WEST);
		header.add(Ui.label(title.toUpperCase(Locale.ROOT), Font.BOLD, -1f, Color.WHITE, SwingConstants.CENTER),
			BorderLayout.CENTER);
		// The same width on the right as the arrow on the left, so the title stays in the middle
		JPanel balance = new JPanel();
		balance.setOpaque(false);
		balance.setPreferredSize(new Dimension(14, 16));
		header.add(balance, BorderLayout.EAST);

		// On the header and on everything in it: a part with a mouse listener of its own (the right-click menu of
		// Completed) would otherwise keep the click for itself
		MouseAdapter click = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					toggle.run();
				}
			}
		};
		header.addMouseListener(click);
		for (Component part : header.getComponents())
		{
			part.addMouseListener(click);
		}
		return header;
	}

	/**
	 * "Show 8 more" under the first upcoming goals of a method, or "Show less" when all are shown.
	 */
	private JPanel moreRow(String method, int hidden, PanelData data)
	{
		boolean more = hidden > 0;
		JPanel row = new JPanel(new BorderLayout());
		row.setBackground(Ui.CARD);
		row.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		row.add(Ui.label(more ? "Show " + hidden + " more" : "Show less", Font.PLAIN, -1.5f, Ui.DIM,
			SwingConstants.CENTER), BorderLayout.CENTER);
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() != MouseEvent.BUTTON1)
				{
					return;
				}
				if (more)
				{
					showAllUpcoming.add(method);
				}
				else
				{
					showAllUpcoming.remove(method);
				}
				refreshLive(lastData == null ? data : lastData);
			}
		});
		return row;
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
}
