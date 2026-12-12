package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.SkillColor;

/**
 * One goal as a card. Open goals look like RuneLite's XP Tracker: icon, skill name, four info labels and a bar with
 * the start and target level and, in the middle, the time left or "Paused". Completed goals are a single line.
 */
final class GoalCard
{
	// The XP Tracker's bar: the empty part is this brownish dark; while paused both parts are one shade darker
	static final Color BAR_BACK = new Color(61, 56, 49);
	private static final Color LABEL = new Color(0xC8C8C8);

	private GoalCard()
	{
	}

	static JPanel create(Goal goal, PanelData data, SkillIconManager icons)
	{
		return tracker(goal, data, icons);
	}

	// ------------------------------------------------------------------ open goals

	private static JPanel tracker(Goal goal, PanelData data, SkillIconManager icons)
	{
		JPanel card = new JPanel(new BorderLayout(6, 4));
		card.setBackground(Ui.CARD);
		card.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		JLabel icon = Ui.iconLabel();
		Ui.setSkillIcon(icon, icons, goal.skill);
		card.add(icon, BorderLayout.WEST);

		JPanel info = new JPanel(new GridLayout(0, 1, 0, 1));
		info.setOpaque(false);
		// Named after the skill, like the XP Tracker, with how it is trained ("Mining  AFK"); the levels are in the bar
		String name = Plan.name(goal.skill);
		JLabel title = Ui.label("<html>" + name + " &nbsp;<font color='#" + hex(Ui.DIM) + "'>"
			+ GoalsView.methodName(goal.method) + "</font></html>", Font.BOLD, -0.5f, Color.WHITE, SwingConstants.LEFT);
		title.setToolTipText(title(goal) + countsToward(goal, data));
		info.add(title);
		String[][] cells = cells(goal, data);
		Columns columns = new Columns();
		if (!cells[0][0].isEmpty() || !cells[1][0].isEmpty())
		{
			info.add(columns.row(cells[0], cells[1]));
		}
		if (!cells[2][0].isEmpty() || !cells[3][0].isEmpty())
		{
			info.add(columns.row(cells[2], cells[3]));
		}
		card.add(info, BorderLayout.CENTER);

		// The filled part grows with the goal; while the skill is paused the bar is one shade darker
		boolean paused = data.session(goal).paused(data.now, data.pauseMillis);
		TrackerBar bar = new TrackerBar(goal.progress(), barColor(goal), paused,
			"Lvl. " + Experience.getLevelForXp(goal.startXp), centerText(goal, data),
			goal.xpGoal ? goal.endLabel() : "Lvl. " + goal.endLabel(),
			data.levelMarkers ? levelMarks(goal) : new double[0]);
		bar.setToolTipText(barTooltip(goal));
		card.add(bar, BorderLayout.SOUTH);
		return card;
	}

	/**
	 * More about a goal, on the bar: XP now and needed, what is left in XP and levels, and when it started.
	 */
	static String barTooltip(Goal goal)
	{
		int from = Experience.getLevelForXp(goal.startXp);
		int to = Experience.getLevelForXp(goal.targetXp);
		int now = Experience.getLevelForXp(Math.max(0, goal.currentXp));
		int levelsLeft = Math.max(0, to - now);
		String started = goal.createdAt > 0 ? "Started " + HistoryView.day(goal.createdAt) + " at level " + from
			: "Started at level " + from;
		return "<html>" + Ui.shortNumber(goal.currentXp) + " / " + Ui.shortNumber(goal.targetXp) + " XP<br>"
			+ Ui.shortNumber(goal.remaining()) + " XP left · " + levelsLeft + (levelsLeft == 1 ? " level" : " levels")
			+ "<br>" + started + "</html>";
	}

	/**
	 * " · counts toward Lunar Diplomacy, Dream Mentor (+2 more)": the quests and diaries of the plan this goal helps
	 * toward; empty when none.
	 */
	static String countsToward(Goal goal, PanelData data)
	{
		if (data.checkpoints.isEmpty() || goal.skill == null)
		{
			return "";
		}
		List<String> names = Checkpoints.countsToward(data.checkpoints, goal.skill,
			Experience.getLevelForXp(goal.startXp), data.ironman);
		if (names.isEmpty())
		{
			return "";
		}
		int shown = Math.min(3, names.size());
		String text = String.join(", ", names.subList(0, shown));
		return " · counts toward " + text + (names.size() > shown ? " (+" + (names.size() - shown) + " more)" : "");
	}

	/**
	 * The info labels in two columns, like the XP Tracker. The right column starts halfway, unless its text would not
	 * fit there: then it moves left as far as the left column allows, so "Actions left: 32.0k" is not cut off. Both
	 * rows use the same split, so the columns stay in line.
	 */
	static final class Columns
	{
		private static final int GAP = 4;
		private final List<InfoCell> left = new ArrayList<>();
		private final List<InfoCell> right = new ArrayList<>();

		JPanel row(String[] leftCell, String[] rightCell)
		{
			JPanel row = new JPanel(null)
			{
				@Override
				public void doLayout()
				{
					int width = getWidth();
					int height = getHeight();
					int split = split(width);
					Component[] parts = getComponents();
					parts[0].setBounds(0, 0, Math.max(0, split - GAP), height);
					parts[1].setBounds(split, 0, Math.max(0, width - split), height);
				}

				@Override
				public Dimension getPreferredSize()
				{
					int height = 0;
					for (Component part : getComponents())
					{
						height = Math.max(height, part.getPreferredSize().height);
					}
					return new Dimension(10, height);
				}
			};
			row.setOpaque(false);
			row.add(cell(leftCell, left));
			row.add(cell(rightCell, right));
			return row;
		}

		private static JComponent cell(String[] cell, List<InfoCell> column)
		{
			if (cell[0].isEmpty())
			{
				return new JLabel();
			}
			InfoCell info = new InfoCell(cell[0], cell[1]);
			column.add(info);
			return info;
		}

		/**
		 * Where the right column starts in a row this wide.
		 */
		int split(int width)
		{
			return split(width, widest(left, false), widest(left, true), widest(right, false), widest(right, true));
		}

		/**
		 * The right column at half the width when it fits there; otherwise as far left as the left column allows.
		 * When the texts do not fit side by side, the right and then also the left cells use their short captions
		 * ("Act. left:"); when even that does not fit, the left column keeps its short text and the right gets the
		 * rest.
		 */
		static int split(int width, int leftWidth, int leftShortWidth, int rightWidth, int rightShortWidth)
		{
			int half = (width + GAP) / 2;
			if (rightWidth <= width - half && leftWidth + GAP <= half)
			{
				return half;
			}
			if (leftWidth + GAP + rightWidth <= width)
			{
				return width - rightWidth;
			}
			int right = Math.min(half, width - rightShortWidth);
			if (leftWidth + GAP <= right)
			{
				return right;
			}
			if (leftShortWidth + GAP <= right)
			{
				return right;
			}
			return Math.min(width, leftShortWidth + GAP);
		}

		private static int widest(List<InfoCell> cells, boolean shortCaption)
		{
			int widest = 0;
			for (InfoCell cell : cells)
			{
				widest = Math.max(widest, cell.width(shortCaption));
			}
			return widest;
		}
	}

	/**
	 * "Caption: value" on one line in the XP Tracker's small font. It never wraps onto a second line, so every card
	 * keeps the same height.
	 */
	private static final class InfoCell extends JComponent
	{
		private final String caption;
		private final String shortCaption;
		private final String value;

		InfoCell(String caption, String value)
		{
			this.caption = caption + " ";
			this.shortCaption = shortCaption(caption) + " ";
			this.value = value;
			setFont(Ui.font(Font.PLAIN, -1.5f));
			setToolTipText(caption + " " + value);
		}

		/**
		 * Width of the text with the full or the short caption.
		 */
		int width(boolean shortened)
		{
			return getFontMetrics(getFont()).stringWidth((shortened ? shortCaption : caption) + value);
		}

		@Override
		public Dimension getPreferredSize()
		{
			FontMetrics metrics = getFontMetrics(getFont());
			return new Dimension(metrics.stringWidth(caption + value), metrics.getHeight());
		}

		@Override
		public Dimension getMinimumSize()
		{
			return new Dimension(0, getPreferredSize().height);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
			// The short caption when the full one does not fit; only the value when even that does not fit
			String shown = caption;
			if (metrics.stringWidth(caption + value) > getWidth())
			{
				shown = metrics.stringWidth(shortCaption + value) <= getWidth() ? shortCaption : "";
			}
			g2.setColor(LABEL);
			g2.drawString(shown, 0, y);
			g2.setColor(Color.WHITE);
			g2.drawString(value, metrics.stringWidth(shown), y);
			g2.dispose();
		}
	}

	/**
	 * A shorter caption for a narrow spot: "Act. left:" for "Actions left:".
	 */
	static String shortCaption(String caption)
	{
		switch (caption)
		{
			case "XP Gained:":
				return "Gained:";
			case "XP Left:":
				return "Left:";
			case "Time left:":
				return "TTL:";
			case "Actions left:":
				return "Act. left:";
			case "Actions/hr:":
				return "Act/hr:";
			default:
				return caption;
		}
	}

	/**
	 * The four info labels as {caption, value}: top left, top right, bottom left, bottom right, as chosen in the settings.
	 */
	private static String[][] cells(Goal goal, PanelData data)
	{
		String[][] cells = new String[4][];
		for (int i = 0; i < 4; i++)
		{
			ProgressionPlannerConfig.InfoLabel label = data.infoLabels[i];
			cells[i] = new String[]{caption(label), value(goal, label, data.session(goal), data.roundedTime)};
		}
		return cells;
	}

	/**
	 * Everything a card shows that changes, as text (for the panel's fingerprint).
	 */
	static String cardText(Goal goal, PanelData data)
	{
		if (goal.status == Goal.Status.COMPLETED)
		{
			return "";
		}
		StringBuilder text = new StringBuilder(centerText(goal, data));
		for (String[] cell : cells(goal, data))
		{
			text.append(cell[1]).append(',');
		}
		return text.toString();
	}

	/**
	 * "XP Gained:", "XP Left:", "XP/hr:", ...; empty for Nothing.
	 */
	static String caption(ProgressionPlannerConfig.InfoLabel label)
	{
		switch (label)
		{
			case GAINED:
				return "XP Gained:";
			case LEFT:
				return "XP Left:";
			case PER_HOUR:
				return "XP/hr:";
			case DONE:
				return "Done:";
			case TIME_LEFT:
				return "Time left:";
			case ACTIONS_DONE:
				return "Actions:";
			case ACTIONS_LEFT:
				return "Actions left:";
			case ACTIONS_PER_HOUR:
				return "Actions/hr:";
			default:
				return "";
		}
	}

	/**
	 * The value for an info label at this moment. While paused the rates stay at the value they had.
	 */
	static String value(Goal goal, ProgressionPlannerConfig.InfoLabel label, SkillSession session, boolean rounded)
	{
		switch (label)
		{
			case GAINED:
				return number(goal.achieved());
			case LEFT:
				return number(goal.remaining());
			case PER_HOUR:
				return number(Math.round(session.xpPerHour()));
			case DONE:
				return (int) Math.floor(goal.progress() * 100) + "%";
			case TIME_LEFT:
			{
				double rate = session.xpPerHour();
				// No XP per hour: never, like the XP Tracker's infinity sign
				if (rate <= 0)
				{
					return Ui.INFINITY;
				}
				double hours = goal.remaining() / rate;
				return rounded ? roundedTime(hours) : timeLeft(hours);
			}
			case ACTIONS_DONE:
				return number(session.actionsDone());
			case ACTIONS_LEFT:
			{
				long left = session.actionsLeft(goal.remaining());
				return left < 0 ? "-" : number(left);
			}
			case ACTIONS_PER_HOUR:
				return number(Math.round(session.actionsPerHour()));
			default:
				return "";
		}
	}

	private static String number(long value)
	{
		return Ui.shortNumber(value);
	}

	/**
	 * Middle of the bar: the chosen label (time left by default) while the skill's tracker runs, otherwise "Paused".
	 */
	private static String centerText(Goal goal, PanelData data)
	{
		SkillSession session = data.session(goal);
		if (session.paused(data.now, data.pauseMillis))
		{
			return "Paused";
		}
		return barText(goal, data.barLabel, session, data.roundedTime);
	}

	/**
	 * A label as one short text for the bar: "43:49", "1,162 XP/hr", "170 XP", "56 left", "75%".
	 */
	private static String barText(Goal goal, ProgressionPlannerConfig.InfoLabel label, SkillSession session,
		boolean rounded)
	{
		String value = value(goal, label, session, rounded);
		switch (label)
		{
			case GAINED:
				return value + " XP";
			case LEFT:
				return value + " left";
			case PER_HOUR:
				return value + " XP/hr";
			case ACTIONS_DONE:
				return value + " actions";
			case ACTIONS_LEFT:
				return value.equals("-") ? "-" : value + " actions left";
			case ACTIONS_PER_HOUR:
				return value + " actions/hr";
			default:
				return value;
		}
	}

	/**
	 * Where the levels between the start and the target are on the bar (0 to 1), for goals over several levels.
	 */
	static double[] levelMarks(Goal goal)
	{
		int base = goal.levelStartXp();
		int from = Experience.getLevelForXp(goal.startXp);
		int to = Experience.getLevelForXp(goal.targetXp);
		if (goal.targetXp <= base || to - from < 2)
		{
			return new double[0];
		}
		double[] marks = new double[to - from - 1];
		for (int level = from + 1; level < to; level++)
		{
			marks[level - from - 1] = (Experience.getXpForLevel(level) - base) / (double) (goal.targetXp - base);
		}
		return marks;
	}

	/**
	 * Time left like RuneLite's XP Tracker: "7 days 04:22:10", "2 hours 43:49", "1 hour 05:10" or "43:49".
	 */
	static String timeLeft(double hours)
	{
		long seconds = Math.max(0, Math.round(hours * 3600));
		long d = seconds / 86_400;
		long h = seconds % 86_400 / 3600;
		long m = seconds % 3600 / 60;
		long s = seconds % 60;
		if (d > 0)
		{
			return d + (d == 1 ? " day " : " days ") + String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
		}
		if (h > 0)
		{
			return h + (h == 1 ? " hour " : " hours ") + String.format(Locale.US, "%02d:%02d", m, s);
		}
		return String.format(Locale.US, "%02d:%02d", m, s);
	}

	/**
	 * Time left rounded down to whole days or hours, so it changes far less often than the exact time: "2 days",
	 * "1 day", "5 hours", "1 hour", or "< 1 hour" in the last hour.
	 */
	static String roundedTime(double hours)
	{
		long seconds = Math.max(0, Math.round(hours * 3600));
		long days = seconds / 86_400;
		if (days > 0)
		{
			return days + (days == 1 ? " day" : " days");
		}
		long h = seconds / 3600;
		if (h > 0)
		{
			return h + (h == 1 ? " hour" : " hours");
		}
		return "< 1 hour";
	}

	static Color barColor(Goal goal)
	{
		return barColor(goal.skill);
	}

	static Color barColor(Skill skill)
	{
		SkillColor color = skill == null ? null : SkillColor.find(skill);
		return color == null ? Ui.GREEN : color.getColor();
	}

	/**
	 * The XP Tracker's progress bar: filled part in the skill's colour, text left, middle and right.
	 */
	private static final class TrackerBar extends JComponent
	{
		private final double progress;
		private final Color color;
		private final Color back;
		private final boolean paused;
		private final String left;
		private final String center;
		private final String right;
		private final double[] marks;

		TrackerBar(double progress, Color color, boolean paused, String left, String center, String right,
			double[] marks)
		{
			this.progress = Math.max(0, Math.min(1, progress));
			this.paused = paused;
			this.color = paused ? color.darker() : color;
			this.back = paused ? BAR_BACK.darker() : BAR_BACK;
			this.left = left;
			this.center = center;
			this.right = right;
			this.marks = marks;
			setFont(Ui.font(Font.PLAIN, -1f));
			setPreferredSize(new Dimension(10, 18));
			setToolTipText(left + "  " + center + "  " + right);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			int w = getWidth();
			int h = getHeight();
			g2.setColor(back);
			g2.fillRect(0, 0, w, h);
			g2.setColor(color);
			g2.fillRect(0, 0, (int) Math.round(w * progress), h);
			g2.setColor(new Color(0, 0, 0, 140));
			for (double mark : marks)
			{
				int x = (int) Math.round(w * mark);
				g2.drawLine(x, 0, x, h - 1);
			}

			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			int y = (h - metrics.getHeight()) / 2 + metrics.getAscent();
			// The levels are grey while paused, like the XP Tracker
			Color ends = paused ? Ui.DIM : Color.WHITE;
			Ui.shadowText(g2, left, 4, y, ends);
			Ui.shadowText(g2, center, (w - metrics.stringWidth(center)) / 2, y, Color.WHITE);
			Ui.shadowText(g2, right, w - 4 - metrics.stringWidth(right), y, ends);
			g2.dispose();
		}
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * The goal's name ("Thieving 1 → 2"), with a real arrow when the panel font has one.
	 */
	static String title(Goal goal)
	{
		String text = goal.describe();
		return text.replace(" -> ", " " + Ui.ARROW + " ");
	}

	private static String hex(Color color)
	{
		return String.format("%06x", color.getRGB() & 0xFFFFFF);
	}
}
