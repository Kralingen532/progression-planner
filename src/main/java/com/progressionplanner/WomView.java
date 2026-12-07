package com.progressionplanner;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;

/**
 * The WOM tab: the account (from Wise Old Man), your nearest 99s, a chart of the XP gained in a skill over a day,
 * week, month or year, and the overall XP gained per period. The data loads by itself; the button at the bottom
 * opens the profile on wiseoldman.net.
 */
final class WomView
{
	private static final Locale EN = Locale.US;
	private static final int MAX_XP = Experience.getXpForLevel(99);
	private static final int NEAREST = 3;
	private static final Color RING = new Color(0xF2B705);
	private static final Color RING_TRACK = new Color(0x3A3F4A);

	// The chart's choices: shown name and Wise Old Man's name
	private static final String[] SKILLS = {"Overall", "Attack", "Defence", "Strength", "Hitpoints", "Ranged",
		"Prayer", "Magic", "Cooking", "Woodcutting", "Fletching", "Fishing", "Firemaking", "Crafting", "Smithing",
		"Mining", "Herblore", "Agility", "Thieving", "Slayer", "Farming", "Runecrafting", "Hunter", "Construction",
		"Sailing"};
	private static final String[] PERIODS = {"Day", "Week", "Month", "Year"};

	private final ProgressionPlannerPlugin plugin;
	private final SkillIconManager icons;

	WomView(ProgressionPlannerPlugin plugin, SkillIconManager icons)
	{
		this.plugin = plugin;
		this.icons = icons;
	}

	JComponent build(PanelData data)
	{
		JPanel column = Ui.column();
		if (data.playerName == null)
		{
			Ui.addSection(column, Ui.header("Wise Old Man"));
			column.add(Ui.card(Ui.note("Log in to load your data from wiseoldman.net.")));
			return column;
		}

		WiseOldMan.Data wom = data.wom;
		boolean loaded = wom != null && wom.error == null && wom.tracked && !data.womLoading;
		if (loaded)
		{
			addAccount(column, data.playerName, wom);
		}
		else
		{
			Ui.addSection(column, Ui.header("Wise Old Man"));
			JPanel card = Ui.card();
			if (data.womLoading)
			{
				card.add(Ui.note("Loading data for " + Ui.escape(data.playerName) + "..."));
			}
			else if (wom == null)
			{
				card.add(Ui.note("No data loaded yet."));
			}
			else if (wom.error != null)
			{
				card.add(Ui.label("Could not load", Font.BOLD, -0.5f, Ui.ORANGE, SwingConstants.LEFT));
				card.add(Ui.note(Ui.escape(wom.error)));
			}
			else
			{
				card.add(Ui.note(Ui.escape(data.playerName) + " is not tracked on Wise Old Man yet. Open your profile below "
					+ "and press Update there."));
			}
			column.add(card);
		}

		addNearest99s(column, data);
		if (loaded)
		{
			addChart(column, data, wom);
			addGains(column, wom);
		}
		Ui.addSection(column, Ui.card(Ui.button("Open profile on wiseoldman.net", plugin::openWiseOldMan)));
		return column;
	}

	private void addAccount(JPanel column, String name, WiseOldMan.Data wom)
	{
		Ui.addSection(column, Ui.header("Account"));
		column.add(Ui.card(
			Ui.columns(
				Ui.tile("Player", name),
				Ui.tile("Type", capitalize(wom.type) + (wom.build == null || "main".equals(wom.build) ? ""
					: " (" + wom.build + ")"))),
			Ui.columns(
				Ui.tile("EHP", String.format(EN, "%.0f h", wom.ehp)),
				Ui.tile("Time to max", wom.ttm > 0 ? String.format(EN, "%.0f h", wom.ttm) : "Maxed"))));
	}

	// ------------------------------------------------------------------ nearest 99s

	/**
	 * The skills closest to level 99 (by share of the XP for 99), from your own levels.
	 */
	private void addNearest99s(JPanel column, PanelData data)
	{
		List<Map.Entry<Skill, Integer>> skills = new ArrayList<>();
		for (Map.Entry<Skill, Integer> entry : data.skillXp.entrySet())
		{
			if (entry.getKey() != Skill.OVERALL && entry.getValue() < MAX_XP)
			{
				skills.add(entry);
			}
		}
		if (skills.isEmpty())
		{
			return;
		}
		skills.sort(Comparator.comparingInt((Map.Entry<Skill, Integer> entry) -> entry.getValue()).reversed());

		Ui.addSection(column, Ui.header("Nearest 99s"));
		for (Map.Entry<Skill, Integer> entry : skills.subList(0, Math.min(NEAREST, skills.size())))
		{
			column.add(nearestRow(entry.getKey(), entry.getValue()));
		}
	}

	private JPanel nearestRow(Skill skill, int xp)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(Ui.CARD);
		row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Ui.BORDER),
			BorderFactory.createEmptyBorder(6, 6, 6, 8)));

		JLabel icon = Ui.iconLabel();
		Ui.setSkillIcon(icon, icons, skill);
		row.add(icon, BorderLayout.WEST);

		long left = MAX_XP - (long) xp;
		row.add(Ui.rows(
			Ui.label("99 " + Plan.name(skill), Font.BOLD, 0f, Color.WHITE, SwingConstants.LEFT),
			Ui.label(Ui.shortNumber(left) + " left", Font.PLAIN, -1.5f, Ui.DIM,
				SwingConstants.LEFT)), BorderLayout.CENTER);

		row.add(new Ring(xp / (double) MAX_XP), BorderLayout.EAST);
		return row;
	}

	/**
	 * A ring that fills clockwise from the top, with the percentage next to it.
	 */
	private static final class Ring extends JComponent
	{
		private static final int SIZE = 22;
		private final double share;
		private final String text;

		Ring(double share)
		{
			this.share = Math.max(0, Math.min(1, share));
			this.text = (int) Math.floor(this.share * 100) + "%";
			setFont(Ui.font(Font.PLAIN, -1f));
			setPreferredSize(new Dimension(SIZE + 32, SIZE + 4));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int y = (getHeight() - SIZE) / 2;
			g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
			g2.setColor(RING_TRACK);
			g2.drawOval(2, y + 1, SIZE - 3, SIZE - 3);
			g2.setColor(RING);
			g2.drawArc(2, y + 1, SIZE - 3, SIZE - 3, 90, -(int) Math.round(share * 360));

			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			g2.setColor(Ui.DIM);
			g2.drawString(text, getWidth() - metrics.stringWidth(text),
				(getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
			g2.dispose();
		}
	}

	// ------------------------------------------------------------------ XP gained per skill

	/**
	 * Pick a skill and a period: a chart of the XP gained in it.
	 */
	private void addChart(JPanel column, PanelData data, WiseOldMan.Data wom)
	{
		Ui.addSection(column, Ui.header("XP gained per skill"));
		JComboBox<String> skill = new JComboBox<>(SKILLS);
		skill.setSelectedItem(shownName(data.chartSkill, SKILLS));
		JComboBox<String> period = new JComboBox<>(PERIODS);
		period.setSelectedItem(shownName(data.chartPeriod, PERIODS));
		Runnable choose = () -> plugin.showChart(((String) skill.getSelectedItem()).toLowerCase(EN),
			((String) period.getSelectedItem()).toLowerCase(EN));
		skill.addActionListener(e -> choose.run());
		period.addActionListener(e -> choose.run());
		// Small drop-downs, so both fit next to each other in the panel
		skill.setPrototypeDisplayValue("Woodcut");
		period.setPrototypeDisplayValue("Month");
		JPanel card = Ui.card(Ui.columns(skill, period));
		column.add(card);

		List<WiseOldMan.Point> points = wom.charts.get(WiseOldMan.chartKey(data.chartSkill, data.chartPeriod));
		if (points == null)
		{
			String key = WiseOldMan.chartKey(data.chartSkill, data.chartPeriod);
			card.add(Ui.note(data.chartLoading ? "Loading..." : wom.failedCharts.contains(key)
				? "Could not load this chart from Wise Old Man. Choose it again in a minute to try again."
				: "No chart loaded yet."));
			return;
		}
		if (points.size() < 2)
		{
			card.add(Ui.note("No XP history for this period yet. Update your profile on wiseoldman.net after "
				+ "playing."));
			return;
		}
		long gained = points.get(points.size() - 1).xp - points.get(0).xp;
		card.add(Ui.label("+" + Ui.shortNumber(gained) + " XP", Font.BOLD, 1f, Color.WHITE, SwingConstants.LEFT));
		card.add(new LineChart(points, data.chartPeriod));
	}

	private static String shownName(String name, String[] choices)
	{
		for (String choice : choices)
		{
			if (choice.equalsIgnoreCase(name))
			{
				return choice;
			}
		}
		return choices[0];
	}

	private void addGains(JPanel column, WiseOldMan.Data wom)
	{
		if (wom.gains.isEmpty())
		{
			return;
		}
		Ui.addSection(column, Ui.header("Gained"));
		JPanel card = Ui.card();
		for (WiseOldMan.Gain gain : wom.gains)
		{
			card.add(Ui.columns(
				Ui.label(capitalize(gain.period), Font.BOLD, -1f, Color.WHITE, SwingConstants.LEFT),
				Ui.label(Ui.shortNumber(gain.xp) + " XP", Font.PLAIN, -1f, Color.WHITE, SwingConstants.RIGHT)));
		}
		column.add(card);
	}

	private static String capitalize(String text)
	{
		if (text == null || text.isEmpty())
		{
			return "-";
		}
		return Character.toUpperCase(text.charAt(0)) + text.substring(1).replace('_', ' ');
	}

	/**
	 * The XP gained since the start of the period (starting at 0), with the most at the top left and the start and
	 * end of the period along the bottom: times for a day, day names for a week, dates for a month or year.
	 */
	private static class LineChart extends JComponent
	{
		private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", EN);
		private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", EN);

		private final List<WiseOldMan.Point> points;
		private final String period;

		LineChart(List<WiseOldMan.Point> points, String period)
		{
			this.points = points;
			this.period = period;
			setPreferredSize(new Dimension(10, 100));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setFont(Ui.font(Font.PLAIN, -3f));
			int labelHeight = g2.getFontMetrics().getHeight();
			int top = labelHeight;
			int bottom = getHeight() - labelHeight - 2;
			int width = getWidth() - 2;

			long base = points.get(0).xp;
			long minTime = points.get(0).time;
			long maxTime = Math.max(minTime + 1, points.get(points.size() - 1).time);
			long high = 1;
			for (WiseOldMan.Point point : points)
			{
				high = Math.max(high, point.xp - base);
			}

			g2.setColor(Ui.BORDER);
			g2.drawLine(0, bottom, width, bottom);

			int[] xs = new int[points.size() + 2];
			int[] ys = new int[points.size() + 2];
			for (int i = 0; i < points.size(); i++)
			{
				WiseOldMan.Point point = points.get(i);
				xs[i] = 1 + (int) Math.round((point.time - minTime) / (double) (maxTime - minTime) * (width - 1));
				ys[i] = bottom - (int) Math.round((point.xp - base) / (double) high * (bottom - top));
			}
			// Close the area under the line
			xs[points.size()] = xs[points.size() - 1];
			ys[points.size()] = bottom;
			xs[points.size() + 1] = xs[0];
			ys[points.size() + 1] = bottom;
			g2.setColor(new Color(0x3E6B3E));
			g2.fillPolygon(xs, ys, xs.length);
			g2.setColor(Ui.GREEN);
			g2.setStroke(new BasicStroke(1.6f));
			g2.drawPolyline(xs, ys, points.size());

			g2.setColor(Ui.DIM);
			g2.drawString(Ui.shortNumber(high), 2, labelHeight - 3);
			String start = label(minTime);
			String end = label(maxTime);
			g2.drawString(start, 1, getHeight() - 2);
			g2.drawString(end, width - g2.getFontMetrics().stringWidth(end), getHeight() - 2);
			g2.dispose();
		}

		private String label(long millis)
		{
			ZonedDateTime time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
			switch (period)
			{
				case "day":
					return TIME.format(time);
				case "week":
					return time.getDayOfWeek().getDisplayName(TextStyle.SHORT, EN);
				default:
					return DATE.format(time);
			}
		}
	}
}
