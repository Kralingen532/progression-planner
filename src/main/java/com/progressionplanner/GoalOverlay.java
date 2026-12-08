package com.progressionplanner;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.api.Experience;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The goals you added to the canvas (right-click a skill or a goal: Add to canvas) on the game screen, in the same
 * style as the XP Tracker's on-screen tracker: the skill icon, two lines (by default XP/hr and TTL) and a bar with
 * the start level, the percentage and the target level. No box around it, nothing clickable.
 * It reads a copy of the goals that the plugin hands it, so drawing every frame costs almost nothing.
 */
class GoalOverlay extends Overlay
{
	// Same sizes as RuneLite's on-screen XP tracker
	private static final int WIDTH = 129;
	private static final int PADDING = 2;
	private static final int ICON = 25;
	private static final int TEXT_LEFT = 33;
	private static final int BAR_HEIGHT = 16;
	private static final int BAR_GAP = 3;
	private static final int GAP = 6;

	private final ProgressionPlannerPlugin plugin;
	private final ProgressionPlannerConfig config;
	private final SkillIconManager icons;

	@Inject
	GoalOverlay(ProgressionPlannerPlugin plugin, ProgressionPlannerConfig config, SkillIconManager icons)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		this.icons = icons;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		List<Goal> goals = plugin.overlayGoals();
		if (goals.isEmpty())
		{
			return null;
		}

		long now = System.currentTimeMillis();
		long pause = plugin.pauseMillis();
		graphics.setFont(FontManager.getRunescapeSmallFont());
		FontMetrics metrics = graphics.getFontMetrics();
		int y = 0;
		for (Goal goal : goals)
		{
			y += drawBox(graphics, metrics, goal, y, now, pause) + GAP;
		}
		return new Dimension(WIDTH, Math.max(0, y - GAP));
	}

	/**
	 * Draws one goal at height y and returns its height.
	 */
	private int drawBox(Graphics2D g, FontMetrics metrics, Goal goal, int y, long now, long pause)
	{
		SkillSession session = plugin.session(goal.skill);
		List<String[]> lines = lines(goal, session);
		// Lines as close together as in the XP tracker
		int lineHeight = metrics.getAscent() + metrics.getDescent() + 1;
		int top = Math.max(ICON, lines.size() * lineHeight);

		BufferedImage image = icons.getSkillImage(goal.skill);
		if (image != null)
		{
			int w = Math.min(ICON, image.getWidth());
			int h = Math.min(ICON, image.getHeight());
			g.drawImage(image, PADDING + 2 + (ICON - w) / 2, y + PADDING + (top - h) / 2, w, h, null);
		}

		int textY = y + PADDING + (top - lines.size() * lineHeight) / 2 + metrics.getAscent();
		for (String[] line : lines)
		{
			Ui.shadowText(g, line[0], TEXT_LEFT, textY, Color.WHITE);
			Ui.shadowText(g, line[1], WIDTH - PADDING - 2 - metrics.stringWidth(line[1]), textY, Color.WHITE);
			textY += lineHeight;
		}

		drawBar(g, metrics, goal, y + PADDING + top + BAR_GAP, session.paused(now, pause));
		return PADDING + top + BAR_GAP + BAR_HEIGHT;
	}

	/**
	 * The two chosen lines (Nothing leaves a line out).
	 */
	private List<String[]> lines(Goal goal, SkillSession session)
	{
		List<String[]> lines = new ArrayList<>();
		for (ProgressionPlannerConfig.InfoLabel label : new ProgressionPlannerConfig.InfoLabel[]{config.overlayLeftLabel(),
			config.overlayRightLabel()})
		{
			if (label == ProgressionPlannerConfig.InfoLabel.NONE)
			{
				continue;
			}
			if (label == ProgressionPlannerConfig.InfoLabel.TIME_LEFT)
			{
				double rate = session.xpPerHour();
				double hours = rate > 0 ? goal.remaining() / rate : 0;
				lines.add(new String[]{"TTL:", rate <= 0 ? "-" : rounded() ? GoalCard.roundedTime(hours) : clock(hours)});
			}
			else
			{
				lines.add(new String[]{GoalCard.caption(label), GoalCard.value(goal, label, session, rounded())});
			}
		}
		return lines;
	}

	private void drawBar(Graphics2D g, FontMetrics metrics, Goal goal, int y, boolean paused)
	{
		int x = 1;
		int width = WIDTH - 2;
		double progress = goal.progress();
		Color color = GoalCard.barColor(goal);
		// One shade darker while the skill is paused, like the XP Tracker
		g.setColor(paused ? GoalCard.BAR_BACK.darker() : GoalCard.BAR_BACK);
		g.fillRect(x, y, width, BAR_HEIGHT);
		g.setColor(paused ? color.darker() : color);
		g.fillRect(x, y, (int) Math.round(width * progress), BAR_HEIGHT);

		String left = String.valueOf(Experience.getLevelForXp(goal.startXp));
		String right = String.valueOf(Experience.getLevelForXp(goal.targetXp));
		String center = String.format(Locale.US, "%.1f%%", progress * 100);
		int textY = y + (BAR_HEIGHT - metrics.getHeight()) / 2 + metrics.getAscent();
		Ui.shadowText(g, left, x + 5, textY, Color.WHITE);
		Ui.shadowText(g, center, x + (width - metrics.stringWidth(center)) / 2, textY, Color.WHITE);
		Ui.shadowText(g, right, x + width - 5 - metrics.stringWidth(right), textY, Color.WHITE);
	}

	/**
	 * Time like the XP Tracker's TTL: "40:56" or "1:02:03".
	 */
	private boolean rounded()
	{
		return config.timeLeftFormat() == ProgressionPlannerConfig.TimeFormat.ROUNDED;
	}

	static String clock(double hours)
	{
		long seconds = Math.max(0, Math.round(hours * 3600));
		long h = seconds / 3600;
		long m = seconds % 3600 / 60;
		long s = seconds % 60;
		return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, s) : String.format(Locale.US, "%02d:%02d", m, s);
	}
}
