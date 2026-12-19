package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
	// The parts of the Plan tab that can be dragged to another place, in their default order
	static final String PLAN = "plan";
	static final String GOALS = "goals";
	static final String REACHED = "reached";
	static final List<String> PARTS = List.of(PLAN, GOALS, PROGRESS, REACHED, SKILLS, UPCOMING);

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
		liveSection = Ui.column();
		buildLive(liveSection, data);
		return liveSection;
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
	 * nothing but the numbers changed). False when there is no such part yet.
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
		boolean planOpen = data.plan != null && !data.planComplete;
		Map<String, JPanel> parts = new LinkedHashMap<>();
		Map<String, JComponent> titles = new LinkedHashMap<>();

		// ---- The plan's name
		if (data.plan != null)
		{
			JPanel part = Ui.column();
			JComponent title = Ui.header("Current plan");
			part.add(title);
			part.add(nameCard(data));
			parts.put(PLAN, part);
			titles.put(PLAN, title);
		}

		// ---- Current goals: one active and one AFK goal
		List<Goal> active = data.activeGoals();
		if (data.plan == null && active.isEmpty())
		{
			// Without a plan there are no goals: a quick start to make one
			quickStart(list, data);
			return;
		}
		JPanel goalsPart = Ui.column();
		JComponent goalsTitle = null;
		if (data.planComplete)
		{
			goalsTitle = celebration();
			goalsPart.add(goalsTitle);
		}
		else if (!active.isEmpty())
		{
			goalsTitle = Ui.header(active.size() == 1 ? "Current goal" : "Current goals");
			goalsPart.add(goalsTitle);
		}
		for (Goal goal : active)
		{
			JPanel card = GoalCard.create(goal, data, icons);
			Ui.attachPopupDeep(card, () -> goalMenu(goal, data));
			goalsPart.add(card);
		}
		if (goalsPart.getComponentCount() > 0)
		{
			parts.put(GOALS, goalsPart);
			titles.put(GOALS, goalsTitle);
		}

		// ---- Overview (extended) in place of Plan progress, then the skills of the plan; each can be turned off
		if (planOpen && (data.overview != ProgressionPlannerConfig.Overview.OFF || data.showPlanProgress))
		{
			boolean overview = data.overview != ProgressionPlannerConfig.Overview.OFF;
			JPanel part = Ui.column();
			JComponent title = foldHeader(PROGRESS, overview ? "Overview" : "Plan progress", data);
			part.add(title);
			if (!data.collapsed.contains(PROGRESS))
			{
				part.add(overview ? overview(data, data.overview == ProgressionPlannerConfig.Overview.EXTENDED)
					: planSummary(data));
			}
			parts.put(PROGRESS, part);
			titles.put(PROGRESS, title);
		}
		if (planOpen && data.showRecentlyReached)
		{
			JPanel part = Ui.column();
			JComponent title = foldHeader(REACHED, "Recently reached", data);
			part.add(title);
			if (!data.collapsed.contains(REACHED))
			{
				part.add(recentlyReachedList(data));
			}
			parts.put(REACHED, part);
			titles.put(REACHED, title);
		}
		if (planOpen && data.showSkillOverview && !data.plan.targets().isEmpty())
		{
			JPanel part = Ui.column();
			JComponent title = foldHeader(SKILLS, "Skills in your plan", data);
			part.add(title);
			if (!data.collapsed.contains(SKILLS))
			{
				part.add(skillOverview(data));
			}
			parts.put(SKILLS, part);
			titles.put(SKILLS, title);
		}

		// ---- Upcoming: the next goals, which start when the current one of their method is reached
		if (planOpen && data.showUpcoming && !data.upcoming.isEmpty())
		{
			JPanel part = Ui.column();
			JComponent title = foldHeader(UPCOMING, "Upcoming goals", data);
			part.add(title);
			if (!data.collapsed.contains(UPCOMING))
			{
				boolean first = true;
				for (String method : Plan.METHODS)
				{
					if (addUpcoming(part, data, method, first))
					{
						first = false;
					}
				}
			}
			parts.put(UPCOMING, part);
			titles.put(UPCOMING, title);
		}

		// ---- In the order you dragged them in
		List<String> shown = new ArrayList<>();
		for (String id : data.partOrder)
		{
			JPanel part = parts.get(id);
			if (part == null)
			{
				continue;
			}
			if (!shown.isEmpty())
			{
				JPanel space = new JPanel();
				space.setOpaque(false);
				space.setPreferredSize(new Dimension(0, PART_GAP));
				list.add(space);
			}
			part.setBorder(PART_BORDER);
			list.add(part);
			shown.add(id);
		}
		if (shown.size() > 1)
		{
			MovePart move = new MovePart(list, shown, parts, data.partOrder);
			for (String id : shown)
			{
				JComponent title = titles.get(id);
				if (title != null)
				{
					move.attach(id, title);
				}
			}
		}
	}

	// The space between two parts: the gap plus the room for the orange line above and below each part
	private static final int PART_GAP = 2;
	private static final Border PART_BORDER = BorderFactory.createEmptyBorder(2, 0, 2, 0);
	private static final Border PART_ABOVE = BorderFactory.createMatteBorder(2, 0, 0, 0, Ui.ORANGE);
	private static final Border PART_BELOW = BorderFactory.createMatteBorder(0, 0, 2, 0, Ui.ORANGE);
	// Set while a part was dragged, so letting go does not also fold it
	private boolean partMoved;

	/**
	 * Click, hold and drag the title of a part (Current plan, Current goals, Overview, Skills in your plan, Upcoming
	 * goals) to move the whole part up or down. While dragging, an orange line shows where it will go. Right-click a
	 * title to put the parts back in their first order.
	 */
	private final class MovePart extends MouseAdapter
	{
		private final JPanel list;
		private final List<String> shown;
		private final Map<String, JPanel> parts;
		private final List<String> order;
		private String source;
		private int startY;
		private int target = -1;

		MovePart(JPanel list, List<String> shown, Map<String, JPanel> parts, List<String> order)
		{
			this.list = list;
			this.shown = shown;
			this.parts = parts;
			this.order = order;
		}

		void attach(String id, JComponent component)
		{
			component.putClientProperty(MovePart.class, id);
			listen(component, id);
			Ui.attachPopupDeep(component, () ->
			{
				JPopupMenu menu = new JPopupMenu();
				JMenuItem reset = item("Reset panel order", "Put the parts of the Plan tab back in their first order", () -> plugin.setPartOrder(null));
				reset.setEnabled(!GoalsView.PARTS.equals(order));
				menu.add(reset);
				return menu;
			});
		}

		private void listen(JComponent component, String id)
		{
			component.putClientProperty(MovePart.class, id);
			component.addMouseListener(this);
			component.addMouseMotionListener(this);
			for (Component child : component.getComponents())
			{
				if (child instanceof JComponent)
				{
					listen((JComponent) child, id);
				}
			}
		}

		@Override
		public void mousePressed(MouseEvent e)
		{
			partMoved = false;
			source = null;
			if (SwingUtilities.isLeftMouseButton(e))
			{
				source = (String) ((JComponent) e.getComponent()).getClientProperty(MovePart.class);
				startY = e.getYOnScreen();
			}
		}

		@Override
		public void mouseDragged(MouseEvent e)
		{
			if (source == null)
			{
				return;
			}
			if (!partMoved)
			{
				if (Math.abs(e.getYOnScreen() - startY) < 6)
				{
					return;
				}
				partMoved = true;
				dragging = true;
				list.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
			}
			int y = SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), list).y;
			int place = shown.size();
			for (int i = 0; i < shown.size(); i++)
			{
				JPanel part = parts.get(shown.get(i));
				if (y < part.getY() + part.getHeight() / 2)
				{
					place = i;
					break;
				}
			}
			if (place == target)
			{
				return;
			}
			target = place;
			clearLine();
			int from = shown.indexOf(source);
			if (target == from || target == from + 1)
			{
				return;
			}
			if (target < shown.size())
			{
				parts.get(shown.get(target)).setBorder(PART_ABOVE);
			}
			else
			{
				parts.get(shown.get(shown.size() - 1)).setBorder(PART_BELOW);
			}
		}

		@Override
		public void mouseReleased(MouseEvent e)
		{
			if (source == null || !partMoved)
			{
				source = null;
				return;
			}
			String moved = source;
			int place = target;
			source = null;
			target = -1;
			dragging = false;
			clearLine();
			list.setCursor(Cursor.getDefaultCursor());
			int from = shown.indexOf(moved);
			if (place >= 0 && place != from && place != from + 1)
			{
				// Before the part it was dropped on, or after the last part shown; parts not shown keep their place
				List<String> next = new ArrayList<>(order);
				next.remove(moved);
				if (place < shown.size())
				{
					next.add(next.indexOf(shown.get(place)), moved);
				}
				else
				{
					next.add(next.indexOf(shown.get(shown.size() - 1)) + 1, moved);
				}
				plugin.setPartOrder(next);
			}
			afterDrag.run();
		}

		private void clearLine()
		{
			for (JPanel part : parts.values())
			{
				part.setBorder(PART_BORDER);
			}
		}
	}

	/**
	 * The "New plan" window (button at the bottom of the panel).
	 */
	void openPlanDialog(Component parent, PanelData data)
	{
		openPlanDialog(parent, data, PlanDialog.Start.NONE);
	}

	/**
	 * The "New plan" window, opening with Templates, Quests or Diaries right away (the quick start buttons).
	 */
	void openPlanDialog(Component parent, PanelData data, PlanDialog.Start start)
	{
		// First read which quests and diaries are done, for "Quests" and "Diaries" in the window
		plugin.loadProgress(progress -> openPlanDialog(parent, data, progress, null, start));
	}

	/**
	 * The New plan window with a quest or diary already chosen (preset), or none (null).
	 */
	void openPlanDialog(Component parent, PanelData data, Requirements.Progress progress, Requirements.Item preset)
	{
		openPlanDialog(parent, data, progress, preset, PlanDialog.Start.NONE);
	}

	private void openPlanDialog(Component parent, PanelData data, Requirements.Progress progress,
		Requirements.Item preset, PlanDialog.Start start)
	{
		PlanDialog.Result result = PlanDialog.show(parent, data, icons, progress, preset, start);
		if (result != null)
		{
			plugin.setPlan(result.targets, result.methods, result.name, result.sources);
		}
	}

	/**
	 * The Edit plan window, filled in with the current plan.
	 */
	void openEditDialog(Component parent, PanelData data)
	{
		if (data.plan == null || data.planComplete)
		{
			return;
		}
		plugin.loadProgress(progress ->
		{
			PlanDialog.Result result = PlanDialog.edit(parent, data, icons, progress);
			if (result != null)
			{
				plugin.editPlan(result.targets, result.methods, result.name);
			}
		});
	}

	/**
	 * The plan's name in orange; right-click to edit or rename it.
	 */
	private JPanel nameCard(PanelData data)
	{
		JPanel card = Ui.card(Ui.plainLabel(data.plan.displayName(), Font.BOLD, 0f, ColorScheme.BRAND_ORANGE,
			SwingConstants.CENTER));
		card.setToolTipText("Right-click to edit or rename your plan");
		Ui.attachPopupDeep(card, () ->
		{
			JPopupMenu menu = new JPopupMenu();
			if (!data.planComplete)
			{
				menu.add(item("Edit plan", "Change levels, methods or skills; what you reached stays",
					() -> openEditDialog(card, data)));
			}
			menu.add(item("Rename plan", "Give your plan another name", () ->
			{
				String name = Ui.askName(card, "Rename plan", data.plan.name);
				if (name != null)
				{
					plugin.renamePlan(name);
				}
			}));
			return menu;
		});
		return card;
	}

	/**
	 * The empty Plan tab: what a plan is, and buttons to start one: a base level, a quest, a diary, or your own.
	 */
	private void quickStart(JPanel list, PanelData data)
	{
		JPanel intro = Ui.card(
			Ui.label("No plan yet", Font.BOLD, 1f, Color.WHITE, SwingConstants.CENTER),
			centredNote("Pick a big target. The plugin cuts it into small goals: one Active and one AFK goal at a "
				+ "time."));
		list.add(intro);
		Object[][] starts = {
			{"Base level for every skill", PlanDialog.Start.BASE,
				"Every skill to at least a level you choose (in Templates)"},
			{"Templates", PlanDialog.Start.TEMPLATES,
				"Quest unlocks such as Barrows gloves, the quest cape, or every diary of a tier"},
			{"Levels for a quest", PlanDialog.Start.QUESTS, "The levels a quest needs, with every quest before it"},
			{"Levels for a diary", PlanDialog.Start.DIARIES, "The levels an achievement diary needs"},
			{"My own plan", PlanDialog.Start.NONE, "Choose skills and levels yourself"}};
		for (Object[] start : starts)
		{
			javax.swing.JButton button = Ui.button((String) start[0], null);
			button.setHorizontalAlignment(SwingConstants.LEFT);
			button.setToolTipText((String) start[2]);
			// An icon before each: drawn ones for base levels, templates and your own plan, the game's for quests and
			// diaries
			if (start[1] == PlanDialog.Start.BASE)
			{
				button.setIcon(OverviewIcons.LEVELS);
			}
			else if (start[1] == PlanDialog.Start.TEMPLATES)
			{
				button.setIcon(OverviewIcons.SCROLL);
			}
			else if (start[1] == PlanDialog.Start.NONE)
			{
				button.setIcon(OverviewIcons.QUILL);
			}
			if (start[1] == PlanDialog.Start.QUESTS && plugin.questIcon() != null)
			{
				button.setIcon(new javax.swing.ImageIcon(plugin.questIcon()));
			}
			if (start[1] == PlanDialog.Start.DIARIES && plugin.diaryIcon() != null)
			{
				button.setIcon(new javax.swing.ImageIcon(plugin.diaryIcon()));
			}
			button.addActionListener(e -> openPlanDialog(button, data, (PlanDialog.Start) start[1]));
			Ui.addSection(list, button);
		}
	}

	private static JLabel centredNote(String text)
	{
		JLabel label = new JLabel("<html><div style='width: 170px; text-align: center'>" + text + "</div></html>",
			SwingConstants.CENTER);
		label.setFont(Ui.font(Font.PLAIN, -1.5f));
		label.setForeground(Ui.DIM);
		return label;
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
	 * Every skill of the plan: the level it started at and the level wanted ("Mining  40 → 70"), and a bar of how much
	 * of that XP is done. Always in XP, whatever the Levels / XP switch of plan progress shows.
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
			int from = start == null ? 1 : start;
			double done = targetXp <= startXp ? 1 : Math.min(1, (now - startXp) / (double) (targetXp - startXp));

			JPanel row = new JPanel(new BorderLayout(6, 0));
			row.setOpaque(false);
			JLabel icon = Ui.iconLabel();
			Ui.setSkillIcon(icon, icons, skill);
			row.add(icon, BorderLayout.WEST);

			JPanel text = new JPanel(new BorderLayout(4, 0));
			text.setOpaque(false);
			JLabel name = Ui.label(Plan.name(skill) + "  " + from + " " + Ui.ARROW + " " + entry.getValue(),
				Font.PLAIN, -1f, Color.WHITE, SwingConstants.LEFT);
			text.add(name, BorderLayout.CENTER);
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
			this(done, color, 5);
		}

		SkillBar(double done, Color color, int height)
		{
			this.done = Math.max(0, Math.min(1, done));
			this.color = color;
			setPreferredSize(new Dimension(10, height));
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
	 * How far the whole plan is (share of its XP gained) and about how long the rest takes at your usual XP per hour;
	 * only skills with a known XP per hour count for the time, the others are named.
	 */
	static final class Estimate
	{
		// Share done, in XP or in levels (the Levels / XP switch)
		int percent;
		long xpDone;
		long xpTotal;
		int levelsDone;
		int levelsTotal;
		boolean inLevels;
		double hours;
		int measured;
		final List<String> unknown = new ArrayList<>();

		static Estimate of(PanelData data)
		{
			Estimate estimate = new Estimate();
			long total = 0;
			long left = 0;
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
				int from = start == null ? 1 : start;
				int level = Math.min(entry.getValue(), Math.max(from, Experience.getLevelForXp(Math.max(0, now))));
				estimate.levelsTotal += Math.max(0, entry.getValue() - from);
				estimate.levelsDone += level - from;
				if (skillLeft > 0)
				{
					double rate = data.rate(skill);
					if (rate > 0)
					{
						estimate.hours += skillLeft / rate;
						estimate.measured++;
					}
					else
					{
						estimate.unknown.add(Plan.name(skill));
					}
				}
			}
			estimate.xpDone = total - left;
			estimate.xpTotal = total;
			estimate.inLevels = data.progressInLevels;
			estimate.percent = data.progressInLevels
				? percent(estimate.levelsDone, estimate.levelsTotal) : percent(estimate.xpDone, estimate.xpTotal);
			return estimate;
		}

		private static int percent(long done, long total)
		{
			return total <= 0 ? 100 : (int) Math.floor(done * 100.0 / total);
		}

		/**
		 * "64 of 110 levels" or "2.9M of 9.4M XP".
		 */
		String amountText()
		{
			return inLevels ? levelsDone + " of " + levelsTotal + " levels"
				: Ui.shortNumber(xpDone) + " of " + Ui.shortNumber(xpTotal) + " XP";
		}

		/**
		 * "About 166 hours of training left", or "About 166 training hours for 4 of 13 skills"; null when no time is
		 * known.
		 */
		String timeText()
		{
			if (hours <= 0)
			{
				return null;
			}
			String time = "About " + duration(hours);
			return unknown.isEmpty() ? time + " of training left"
				: time.replace(" hour", " training hour") + " for " + measured + " of " + (measured + unknown.size())
				+ " skills";
		}

		String unknownText()
		{
			return unknown.isEmpty() ? null : "Not measured yet: " + String.join(", ", unknown)
				+ ". Train them a while for a time estimate.";
		}
	}

	private JPanel planSummary(PanelData data)
	{
		Estimate estimate = Estimate.of(data);
		JPanel card = Ui.card();
		{
			card.add(spread(Ui.label(estimate.percent + "% done", Font.BOLD, -1f, Color.WHITE, SwingConstants.LEFT),
				Ui.label(estimate.amountText(), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.RIGHT)));
			card.add(new SkillBar(estimate.percent / 100.0, Ui.ORANGE, 6));
		}
		card.add(modeSwitch(data));
		addEstimate(card, estimate);
		return card;
	}

	private static void addEstimate(JPanel card, Estimate estimate)
	{
		// Only what is known: the time of the skills with an XP/hr, and which skills are not measured yet
		if (estimate.timeText() != null)
		{
			card.add(Ui.label(estimate.timeText(), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT));
		}
		if (estimate.unknownText() != null)
		{
			card.add(Ui.note(estimate.unknownText()));
		}
	}

	// ------------------------------------------------------------------ plan overview

	/**
	 * Goals of the plan: reached since it was made, and all of them (reached, open and still to come).
	 */
	static int[] goalCount(PanelData data)
	{
		int reached = 0;
		int open = 0;
		for (Goal goal : data.goals)
		{
			if (goal.status == Goal.Status.COMPLETED && goal.completedAt >= data.plan.createdAt && goal.skill != null
				&& data.plan.target.containsKey(goal.skill.name()))
			{
				reached++;
			}
			else if (goal.isOpen())
			{
				open++;
			}
		}
		return new int[]{reached, reached + open + data.upcoming.size()};
	}

	/**
	 * One thing reached: a goal, or a quest or diary of the plan done.
	 */
	static final class Reached
	{
		final String text;
		final long at;

		Reached(String text, long at)
		{
			this.text = text;
			this.at = at;
		}
	}

	/**
	 * What was reached lately in this plan, goals and quests or diaries mixed, newest first; at most "most".
	 */
	static List<Reached> recentlyReached(PanelData data, int most)
	{
		List<Reached> all = new ArrayList<>();
		for (Goal goal : data.goals)
		{
			if (goal.status == Goal.Status.COMPLETED && goal.completedAt > 0 && goal.completedAt >= data.plan.createdAt)
			{
				all.add(new Reached(GoalCard.title(goal), goal.completedAt));
			}
		}
		data.plan.finishedAt.forEach((key, at) ->
		{
			Requirements.Item item = Requirements.get(key);
			if (item != null)
			{
				all.add(new Reached(item.name() + " done", at));
			}
		});
		all.sort(Comparator.comparingLong((Reached reached) -> reached.at).reversed());
		return all.size() > most ? new ArrayList<>(all.subList(0, most)) : all;
	}

	/**
	 * The date the plan is likely done: the training time left at the hours you train per day on average (measured
	 * over the last whole days, see PlayTime). Before 3 whole days are measured: when it will be known.
	 */
	static String estimatedDone(PanelData data, double hours)
	{
		if (data.hoursPerDay < 0)
		{
			int left = Math.max(1, PlayTime.MIN_DAYS - data.playDays);
			return "known in " + left + (left == 1 ? " day" : " days");
		}
		if (hours <= 0 || data.hoursPerDay == 0)
		{
			return "not known yet";
		}
		long days = (long) Math.ceil(hours / data.hoursPerDay);
		if (days > 36_500)
		{
			return "more than 100 years";
		}
		return Ui.date(java.time.LocalDate.ofEpochDay(data.today + days));
	}

	private static String day(long millis)
	{
		return Ui.date(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate());
	}

	/**
	 * Small grey wrapping text, as wide as a card.
	 */
	private static JLabel smallNote(String html)
	{
		return smallNote(html, 175);
	}

	private static JLabel smallNote(String html, int width)
	{
		JLabel label = new JLabel("<html><body style='width: " + width + "px'>" + html + "</body></html>");
		label.setFont(Ui.font(Font.PLAIN, -1.5f));
		label.setForeground(Ui.DIM);
		return label;
	}

	// What the checkpoints look at, for the tooltips
	private static final String CHECKS = "Checks levels, quests, combat level and quest points, not items.";

	/**
	 * "Levels ready for 42 of 150 quests" (or "quests and diaries", or "diaries").
	 */
	private static String readyText(PanelData data)
	{
		boolean quests = false;
		boolean diaries = false;
		for (Checkpoints.Checkpoint checkpoint : data.checkpoints)
		{
			quests |= !checkpoint.item.isDiary();
			diaries |= checkpoint.item.isDiary();
		}
		String kind = quests && diaries ? "quests and diaries" : diaries ? "diaries" : "quests";
		return "Levels ready for " + Checkpoints.levelsReady(data.checkpoints) + " of " + data.checkpoints.size() + " "
			+ kind;
	}

	/**
	 * Extended plan overview (in place of Plan progress): how far the plan is, levels gained, goals reached, skills
	 * done, when it started and the time left; the next checkpoints; and what was reached lately.
	 */
	private JPanel overview(PanelData data, boolean extended)
	{
		Estimate estimate = Estimate.of(data);
		int[] goals = goalCount(data);
		int gained = 0;
		int done = 0;
		Map<Skill, Integer> targets = data.plan.targets();
		for (Map.Entry<Skill, Integer> entry : targets.entrySet())
		{
			Integer start = data.plan.start.get(entry.getKey().name());
			Integer xp = data.skillXp.get(entry.getKey());
			int level = xp == null ? (start == null ? 1 : start) : Experience.getLevelForXp(xp);
			gained += Math.max(0, Math.min(level, entry.getValue()) - (start == null ? 1 : start));
			if (level >= entry.getValue())
			{
				done++;
			}
		}

		JPanel card = Ui.card();
		card.add(spread(Ui.label("Plan", Font.BOLD, 0f, Color.WHITE, SwingConstants.LEFT),
			Ui.label(estimate.percent + "%", Font.BOLD, 0f, Color.WHITE, SwingConstants.RIGHT)));
		card.add(new SkillBar(estimate.percent / 100.0, Ui.ORANGE, 6));
		card.add(Ui.label(estimate.amountText(), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT));
		card.add(modeSwitch(data));

		// What is done in three small tiles side by side, then the time in a framed box under them
		// Compact: the tiles and the training time left; Extended adds the start date and how many skills the time counts
		JPanel tiles = new JPanel(new GridLayout(1, 3, 4, 0));
		tiles.setOpaque(false);
		tiles.add(tile(OverviewIcons.LEVELS, "Levels", "+" + gained));
		tiles.add(tile(OverviewIcons.GOALS, "Goals", goals[0] + " / " + goals[1]));
		tiles.add(tile(OverviewIcons.SKILLS, "Skills", done + " / " + targets.size()));
		card.add(tiles);

		JPanel facts = box();
		if (extended && data.plan.createdAt > 0)
		{
			facts.add(fact(OverviewIcons.STARTED, "Started", day(data.plan.createdAt)));
		}
		if (data.showPlanProgress)
		{
			JPanel time = fact(OverviewIcons.TIME, "Training left",
				estimate.hours > 0 ? duration(estimate.hours) : "not known yet");
			if (!extended && estimate.unknownText() != null)
			{
				// Compact: which skills the time leaves out, on hover
				time.setToolTipText(estimate.unknownText());
				for (Component child : time.getComponents())
				{
					((JComponent) child).setToolTipText(estimate.unknownText());
				}
			}
			facts.add(time);
			if (extended)
			{
				facts.add(fact(OverviewIcons.FINISH, "Finish date", estimatedDone(data, estimate.hours)));
			}
			if (extended && !estimate.unknown.isEmpty() && estimate.hours > 0)
			{
				facts.add(fact(OverviewIcons.MEASURED, "Measured", estimate.measured + " of "
					+ (estimate.measured + estimate.unknown.size()) + " skills"));
			}
		}
		if (facts.getComponentCount() > 0)
		{
			card.add(facts);
		}
		// Skills without an XP/hr yet, in a box of their own
		if (extended && data.showPlanProgress && estimate.unknownText() != null)
		{
			JPanel info = box();
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			JLabel icon = new JLabel(OverviewIcons.INFO);
			icon.setVerticalAlignment(SwingConstants.TOP);
			line.add(icon, BorderLayout.WEST);
			line.add(smallNote(Ui.escape(estimate.unknownText()), 130), BorderLayout.CENTER);
			info.add(line);
			card.add(info);
		}

		JPanel column = Ui.column();
		column.add(card);
		if (!data.checkpoints.isEmpty())
		{
			JPanel checkpoints = listCard(extended ? "Next checkpoints" : "Next checkpoint", CHECKS);
			if (data.checkpoints.size() > (extended ? Checkpoints.SHOWN : 1))
			{
				checkpoints.add(listRow(Ui.label(readyText(data), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT)));
			}
			// Compact: only the next one
			List<Checkpoints.Checkpoint> next = Checkpoints.next(data.checkpoints, extended ? Checkpoints.SHOWN : 1);
			if (next.isEmpty())
			{
				checkpoints.add(listRow(Ui.label("Every quest and diary done", Font.PLAIN, -1.5f, Ui.GREEN,
					SwingConstants.LEFT)));
			}
			for (Checkpoints.Checkpoint checkpoint : next)
			{
				checkpoints.add(listRow(checkpointRow(checkpoint)));
			}
			Ui.addSection(column, checkpoints);
		}

		return column;
	}

	/**
	 * The Recently reached part: the last three goals reached in the plan (and quests or diaries done), newest first,
	 * each with its date.
	 */
	private JPanel recentlyReachedList(PanelData data)
	{
		JPanel list = Ui.column();
		List<Reached> recent = recentlyReached(data, 3);
		JPanel card = listCard(null, null);
		if (recent.isEmpty())
		{
			card.add(listRow(Ui.label("Nothing reached yet in this plan", Font.PLAIN, -1.5f, Ui.DIM,
				SwingConstants.LEFT)));
		}
		for (Reached reached : recent)
		{
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			line.add(Ui.symbol("\u2714", -2f, Ui.GREEN), BorderLayout.WEST);
			JLabel text = Ui.plainLabel(reached.text, Font.PLAIN, -1.5f, Color.WHITE, SwingConstants.LEFT);
			text.setMinimumSize(new Dimension(0, 0));
			line.add(text, BorderLayout.CENTER);
			line.add(Ui.label(day(reached.at), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.RIGHT), BorderLayout.EAST);
			line.setToolTipText(reached.text + Ui.DOT + day(reached.at));
			card.add(listRow(line));
		}
		list.add(card);
		return list;
	}

	/**
	 * The tooltip of a checkpoint: with every level there only that ("You have the levels to start Priest in
	 * Peril."), otherwise what is still needed.
	 */
	static String checkpointTooltip(Checkpoints.Checkpoint checkpoint)
	{
		if (checkpoint.status == Checkpoints.Status.READY)
		{
			return "You have the levels to start " + checkpoint.name() + (checkpoint.withBoost ? " (with a boost)" : "")
				+ ".";
		}
		return checkpoint.details() + ".";
	}

	/**
	 * A framed box inside a card, a shade darker, with rounded corners.
	 */
	private static JPanel box()
	{
		JPanel box = new JPanel(new net.runelite.client.ui.DynamicGridLayout(0, 1, 0, 3))
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
					java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(BOX);
				g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
				g2.setColor(Ui.BORDER);
				g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
				g2.dispose();
			}
		};
		box.setOpaque(false);
		box.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
		return box;
	}

	// The background of a framed box: a shade darker than a card
	private static final Color BOX = new Color(0x1E1E1E);

	/**
	 * A card with a framed title on top and rows under it, each row with a line above it.
	 */
	private static JPanel listCard(String title, String tooltip)
	{
		JPanel card = new JPanel(new net.runelite.client.ui.DynamicGridLayout(0, 1, 0, 0));
		card.setBackground(Ui.CARD);
		card.setBorder(BorderFactory.createLineBorder(Ui.BORDER));
		if (title == null)
		{
			// Without a heading: the part's own title says what it is
			return card;
		}
		JLabel heading = Ui.label(title, Font.BOLD, 0f, Color.WHITE, SwingConstants.LEFT);
		heading.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Ui.BORDER),
			BorderFactory.createEmptyBorder(5, 6, 5, 6)));
		heading.setOpaque(true);
		heading.setBackground(BOX);
		if (tooltip != null)
		{
			heading.setToolTipText(tooltip);
		}
		card.add(heading);
		return card;
	}

	/**
	 * One row of a list card, with a thin line under it.
	 */
	private static JComponent listRow(JComponent content)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
			BorderFactory.createEmptyBorder(4, 6, 4, 6)));
		row.add(content, BorderLayout.CENTER);
		row.setToolTipText(content.getToolTipText());
		return row;
	}

	// The line between the rows of a list card
	private static final Color LINE = new Color(0x2E2E2E);

	/**
	 * One checkpoint: a Q or D badge, the name, and its status in colour (green ready, red needed first).
	 */
	private JPanel checkpointRow(Checkpoints.Checkpoint checkpoint)
	{
		JPanel row = new JPanel(new BorderLayout(5, 0));
		row.setOpaque(false);
		JLabel badge;
		// The game's own icons: blue for a quest, green for a diary
		java.awt.image.BufferedImage icon = checkpoint.item.isDiary() ? plugin.diaryIcon() : plugin.questIcon();
		if (icon != null)
		{
			badge = new JLabel(new javax.swing.ImageIcon(icon));
		}
		else
		{
			badge = Ui.label(checkpoint.item.isDiary() ? "D" : "Q", Font.BOLD, -1.5f, Color.WHITE,
				SwingConstants.CENTER);
			badge.setOpaque(true);
			badge.setBackground(checkpoint.item.isDiary() ? new Color(0x6A4A1E) : new Color(0x2E4A7A));
		}
		badge.setPreferredSize(new Dimension(14, 14));
		row.add(badge, BorderLayout.WEST);
		JLabel name = Ui.plainLabel(checkpoint.name(), Font.PLAIN, -1.5f, Color.WHITE, SwingConstants.LEFT);
		name.setMinimumSize(new Dimension(0, 0));
		row.add(name, BorderLayout.CENTER);
		Color color = checkpoint.status == Checkpoints.Status.READY ? Ui.GREEN
			: checkpoint.status == Checkpoints.Status.DO_FIRST ? Ui.RED : Ui.DIM;
		row.add(Ui.label(checkpoint.statusText(), Font.PLAIN, -1.5f, color, SwingConstants.RIGHT), BorderLayout.EAST);
		row.setToolTipText(checkpointTooltip(checkpoint));
		for (Component child : row.getComponents())
		{
			((JComponent) child).setToolTipText(row.getToolTipText());
		}
		return row;
	}

	/**
	 * The Levels / XP switch: how plan progress is counted. The chosen one is framed in orange.
	 */
	private JPanel modeSwitch(PanelData data)
	{
		JPanel row = new JPanel(new GridLayout(1, 2, 0, 0));
		row.setOpaque(false);
		for (boolean levels : new boolean[]{true, false})
		{
			boolean chosen = levels == data.progressInLevels;
			JLabel option = Ui.label(levels ? "Levels" : "XP", Font.PLAIN, -1.5f, chosen ? Ui.ORANGE : Color.WHITE,
				SwingConstants.CENTER);
			option.setOpaque(true);
			option.setBackground(Ui.CARD.darker());
			option.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createLineBorder(chosen ? Ui.ORANGE : Ui.BORDER),
				BorderFactory.createEmptyBorder(2, 0, 2, 0)));
			option.setToolTipText(levels ? "Count plan progress in levels" : "Count plan progress in XP");
			if (!chosen)
			{
				option.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
				option.addMouseListener(new MouseAdapter()
				{
					@Override
					public void mouseClicked(MouseEvent e)
					{
						if (e.getButton() == MouseEvent.BUTTON1)
						{
							plugin.setProgressInLevels(levels);
						}
					}
				});
			}
			row.add(option);
		}
		return row;
	}

	/**
	 * A caption and its value on one line, like "Levels gained   +23".
	 */
	private static final int FACT_CAPTION = 84;

	private static JPanel fact(OverviewIcons icon, String caption, String value)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setOpaque(false);
		row.add(new JLabel(icon), BorderLayout.WEST);
		JPanel text = new JPanel(new BorderLayout(4, 0));
		text.setOpaque(false);
		JLabel name = Ui.label(caption, Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT);
		// Room for the longest caption ("Time remaining"), so the values line up
		name.setPreferredSize(new Dimension(FACT_CAPTION, name.getPreferredSize().height));
		text.add(name, BorderLayout.WEST);
		text.add(Ui.label(value, Font.PLAIN, -1.5f, Color.WHITE, SwingConstants.RIGHT), BorderLayout.CENTER);
		row.add(text, BorderLayout.CENTER);
		return row;
	}

	/**
	 * A small framed tile: an icon, a caption under it and the value under that, all centred.
	 */
	private static JPanel tile(OverviewIcons icon, String caption, String value)
	{
		JPanel tile = box();
		tile.setBorder(BorderFactory.createEmptyBorder(5, 2, 5, 2));
		JLabel picture = new JLabel(icon);
		picture.setHorizontalAlignment(SwingConstants.CENTER);
		tile.add(picture);
		tile.add(Ui.label(caption, Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.CENTER));
		tile.add(Ui.label(value, Font.BOLD, -1f, Color.WHITE, SwingConstants.CENTER));
		return tile;
	}

	private static JPanel spread(JComponent left, JComponent right)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		row.add(left, BorderLayout.CENTER);
		row.add(right, BorderLayout.EAST);
		return row;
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
		// Hours of training, never days: "2 days" would read as two days on the calendar
		long wholeHours = Math.max(1, Math.round(hours));
		if (wholeHours == 1)
		{
			return "1 hour";
		}
		return (wholeHours < 1_000 ? String.valueOf(wholeHours) : Ui.shortNumber(wholeHours)) + " hours";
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
		int target = step.targetXp();

		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(Ui.CARD);
		row.setBorder(ROW_BORDER);

		JLabel icon = Ui.iconLabel();
		Ui.setSkillIcon(icon, icons, skill);
		row.add(icon, BorderLayout.WEST);

		row.add(Ui.rows(
			Ui.label(name, Font.BOLD, -1f, Color.WHITE, SwingConstants.LEFT),
			Ui.label(step.amount(), Font.PLAIN, -1.5f, Ui.DIM, SwingConstants.LEFT)),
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
			replace.add(item(step.describe(), null, () -> plugin.replaceGoal(goal.id, step)));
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

	/**
	 * A header that folds its part of the Plan tab away when clicked, and opens it again (remembered).
	 */
	private JPanel foldHeader(String part, String title, PanelData data)
	{
		boolean collapsed = data.collapsed.contains(part);
		JPanel header = foldingHeader(title, collapsed, () ->
		{
			if (!partMoved)
			{
				plugin.setCollapsed(part, !collapsed);
			}
		});
		header.setToolTipText("Click to hide or show, drag to move");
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
