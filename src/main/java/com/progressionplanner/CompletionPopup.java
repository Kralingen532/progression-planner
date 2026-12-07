package com.progressionplanner;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;
import javax.inject.Inject;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * A short celebration at the top of the game screen when you reach a goal ("Goal reached!" with the skill icon and
 * the goal), and a bigger one when the whole plan is done. Each shows a few seconds and fades out; the sound comes
 * from the celebration sound. Several in a row wait their turn. Only information:
 * nothing clickable.
 */
class CompletionPopup extends Overlay
{
	private static final long SHOW_MILLIS = 4_000;
	private static final long FADE_MILLIS = 600;
	private static final int PAD_X = 12;
	private static final int PAD_Y = 8;
	private static final int ICON = 28;
	private static final Color BACKGROUND = new Color(30, 24, 16, 220);
	private static final Color EDGE = new Color(15, 10, 5, 230);
	private static final Color GOLD = new Color(205, 165, 75);
	private static final Color TITLE = new Color(255, 205, 50);
	private static final Color TEXT = Color.WHITE;

	private final Deque<Notice> queue = new ArrayDeque<>();

	private static final class Notice
	{
		final String title;
		final String text;
		final BufferedImage icon;
		final boolean big;
		long shownAt;

		Notice(String title, String text, BufferedImage icon, boolean big)
		{
			this.title = title;
			this.text = text;
			this.icon = icon;
			this.big = big;
		}
	}

	@Inject
	CompletionPopup()
	{
		setPosition(OverlayPosition.TOP_CENTER);
	}

	/**
	 * Queues a pop-up.
	 */
	synchronized void show(String title, String text, BufferedImage icon, boolean big)
	{
		queue.add(new Notice(title, text, icon, big));
	}

	synchronized void clear()
	{
		queue.clear();
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Notice notice;
		long now = System.currentTimeMillis();
		synchronized (this)
		{
			notice = queue.peek();
			if (notice != null && notice.shownAt > 0 && now - notice.shownAt > SHOW_MILLIS)
			{
				queue.poll();
				notice = queue.peek();
			}
			if (notice == null)
			{
				return null;
			}
			if (notice.shownAt == 0)
			{
				notice.shownAt = now;
			}
		}

		// The game's pixel font at its own size: scaled up, its letters blur ("!" looks like "l")
		Font titleFont = FontManager.getRunescapeBoldFont();
		Font textFont = FontManager.getRunescapeFont();
		FontMetrics titleMetrics = graphics.getFontMetrics(titleFont);
		FontMetrics textMetrics = graphics.getFontMetrics(textFont);
		int titleWidth = titleMetrics.stringWidth(notice.title);
		int textWidth = textMetrics.stringWidth(notice.text);
		int block = Math.max(titleWidth, textWidth);
		int iconSpace = notice.icon != null ? ICON + 10 : 0;
		int width = Math.max(PAD_X * 2 + iconSpace + block, notice.big ? 260 : 180);
		// The icon and the two lines together sit in the middle; each line is centred in its column
		int blockLeft = (width - iconSpace - block) / 2 + iconSpace;
		int height = PAD_Y * 2 + titleMetrics.getHeight() + textMetrics.getHeight();
		height = Math.max(height, ICON + PAD_Y * 2);

		// A copy of the graphics, so the stroke and smoothing set here do not leak into other overlays
		Graphics2D g = (Graphics2D) graphics.create();
		long left = SHOW_MILLIS - (now - notice.shownAt);
		float alpha = left < FADE_MILLIS ? Math.max(0f, left / (float) FADE_MILLIS) : 1f;
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

		g.setColor(BACKGROUND);
		g.fillRoundRect(0, 0, width, height, 8, 8);
		g.setStroke(new BasicStroke(2f));
		g.setColor(EDGE);
		g.drawRoundRect(0, 0, width - 1, height - 1, 8, 8);
		g.setColor(GOLD);
		g.drawRoundRect(2, 2, width - 5, height - 5, 6, 6);

		if (notice.icon != null)
		{
			g.drawImage(notice.icon, blockLeft - iconSpace + (ICON - notice.icon.getWidth()) / 2,
				(height - notice.icon.getHeight()) / 2, null);
		}
		int y = (height - titleMetrics.getHeight() - textMetrics.getHeight()) / 2 + titleMetrics.getAscent();
		g.setFont(titleFont);
		Ui.shadowText(g, notice.title, blockLeft + (block - titleWidth) / 2, y, TITLE);
		y += titleMetrics.getDescent() + textMetrics.getAscent();
		g.setFont(textFont);
		Ui.shadowText(g, notice.text, blockLeft + (block - textWidth) / 2, y, TEXT);

		g.dispose();
		return new Dimension(width, height);
	}
}
