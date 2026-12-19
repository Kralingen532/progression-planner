package com.progressionplanner;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;

/**
 * Small drawn icons for the Overview, in the gold, brown and steel colours of the game's interface: a bar chart,
 * a target, crossed swords, a calendar, an hourglass, a ruler and an info sign. Drawn in code, so nothing from the
 * game is copied and they stay sharp at any size.
 */
enum OverviewIcons implements Icon
{
	LEVELS,
	GOALS,
	SKILLS,
	STARTED,
	// A chequered flag: the date the plan is likely done
	FINISH,
	TIME,
	MEASURED,
	INFO,
	// For the quick start buttons: a scroll (templates) and a quill (your own plan)
	SCROLL,
	QUILL;

	static final int SIZE = 16;
	private static final Color GOLD = new Color(0xD8B25A);
	private static final Color DARK_GOLD = new Color(0x8A6A2A);
	private static final Color OUTLINE = new Color(0x3A2A12);
	private static final Color STEEL = new Color(0xC9CDD2);
	private static final Color SAND = new Color(0xE6D3A3);
	private static final Color GREY = new Color(0x9A9A9A);

	@Override
	public int getIconWidth()
	{
		return SIZE;
	}

	@Override
	public int getIconHeight()
	{
		return SIZE;
	}

	@Override
	public void paintIcon(Component c, Graphics graphics, int x, int y)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.translate(x, y);
		g.setStroke(new BasicStroke(1f));
		switch (this)
		{
			case LEVELS:
				bar(g, 2, 9, 3, 6);
				bar(g, 6.5, 5, 3, 10);
				bar(g, 11, 2, 3, 13);
				break;
			case GOALS:
				for (int r = 7; r >= 1; r -= 3)
				{
					g.setColor(r % 2 == 1 ? GOLD : DARK_GOLD);
					g.fill(new Ellipse2D.Double(8 - r, 8 - r, r * 2, r * 2));
				}
				g.setColor(OUTLINE);
				g.draw(new Ellipse2D.Double(1, 1, 14, 14));
				g.setColor(STEEL);
				g.setStroke(new BasicStroke(1.5f));
				g.drawLine(8, 8, 14, 2);
				break;
			case SKILLS:
				sword(g, false);
				sword(g, true);
				break;
			case STARTED:
				g.setColor(SAND);
				g.fill(new RoundRectangle2D.Double(1.5, 3, 13, 11.5, 2, 2));
				g.setColor(DARK_GOLD);
				g.fillRect(2, 3, 12, 3);
				g.setColor(OUTLINE);
				g.draw(new RoundRectangle2D.Double(1.5, 3, 13, 11.5, 2, 2));
				g.drawLine(5, 1, 5, 4);
				g.drawLine(11, 1, 11, 4);
				for (int row = 0; row < 2; row++)
				{
					for (int col = 0; col < 3; col++)
					{
						g.fillRect(4 + col * 3, 8 + row * 3, 2, 2);
					}
				}
				break;
			case FINISH:
				g.setColor(OUTLINE);
				g.fillRect(2, 1, 2, 14);
				g.setColor(SAND);
				g.fillRect(4, 2, 10, 7);
				g.setColor(OUTLINE);
				for (int row = 0; row < 3; row++)
				{
					for (int col = 0; col < 5; col++)
					{
						if ((row + col) % 2 == 0)
						{
							g.fillRect(4 + col * 2, 2 + row * 2, 2, 2);
						}
					}
				}
				g.drawRect(4, 2, 9, 6);
				break;
			case TIME:
				Path2D glass = new Path2D.Double();
				glass.moveTo(4, 2);
				glass.lineTo(12, 2);
				glass.lineTo(8.6, 8);
				glass.lineTo(12, 14);
				glass.lineTo(4, 14);
				glass.lineTo(7.4, 8);
				glass.closePath();
				g.setColor(SAND);
				g.fill(glass);
				g.setColor(GOLD);
				g.fillPolygon(new int[]{5, 11, 8}, new int[]{14, 14, 10}, 3);
				g.setColor(OUTLINE);
				g.draw(glass);
				g.setColor(DARK_GOLD);
				g.fillRect(3, 1, 10, 2);
				g.fillRect(3, 13, 10, 2);
				break;
			case MEASURED:
				g.rotate(-Math.PI / 4, 8, 8);
				g.setColor(GOLD);
				g.fill(new RoundRectangle2D.Double(0.5, 5, 15, 6, 1.5, 1.5));
				g.setColor(OUTLINE);
				g.draw(new RoundRectangle2D.Double(0.5, 5, 15, 6, 1.5, 1.5));
				for (int i = 3; i < 15; i += 3)
				{
					g.drawLine(i, 5, i, i % 2 == 0 ? 8 : 7);
				}
				break;
			case SCROLL:
				g.setColor(SAND);
				g.fillRect(3, 3, 10, 10);
				g.setColor(DARK_GOLD);
				g.fill(new RoundRectangle2D.Double(1.5, 1.5, 13, 3.5, 3, 3));
				g.fill(new RoundRectangle2D.Double(1.5, 11, 13, 3.5, 3, 3));
				g.setColor(OUTLINE);
				g.draw(new RoundRectangle2D.Double(1.5, 1.5, 13, 3.5, 3, 3));
				g.draw(new RoundRectangle2D.Double(1.5, 11, 13, 3.5, 3, 3));
				g.drawLine(3, 5, 3, 11);
				g.drawLine(13, 5, 13, 11);
				g.drawLine(5, 7, 11, 7);
				g.drawLine(5, 9, 10, 9);
				break;
			case QUILL:
				Path2D feather = new Path2D.Double();
				feather.moveTo(14.5, 1.5);
				feather.curveTo(9, 2, 5, 6, 4, 11);
				feather.lineTo(6, 11);
				feather.curveTo(10, 9, 13, 6, 14.5, 1.5);
				feather.closePath();
				g.setColor(SAND);
				g.fill(feather);
				g.setColor(OUTLINE);
				g.draw(feather);
				g.drawLine(14, 2, 5, 11);
				g.setColor(STEEL);
				g.setStroke(new BasicStroke(1.5f));
				g.drawLine(5, 11, 2, 14);
				break;
			default:
				g.setColor(GREY);
				g.fill(new Ellipse2D.Double(1, 1, 14, 14));
				g.setColor(new Color(0x2B2B2B));
				g.setFont(new Font(Font.SERIF, Font.BOLD, 12));
				g.drawString("i", 6, 13);
				break;
		}
		g.dispose();
	}

	private static void bar(Graphics2D g, double x, double y, double w, double h)
	{
		g.setColor(GOLD);
		g.fill(new java.awt.geom.Rectangle2D.Double(x, y, w, h));
		g.setColor(OUTLINE);
		g.draw(new java.awt.geom.Rectangle2D.Double(x, y, w, h));
	}

	private static void sword(Graphics2D g, boolean mirrored)
	{
		Graphics2D s = (Graphics2D) g.create();
		if (mirrored)
		{
			s.translate(16, 0);
			s.scale(-1, 1);
		}
		// Blade from the top left to the bottom right, a gold guard and grip near the bottom
		s.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		s.setColor(STEEL);
		s.drawLine(2, 2, 11, 11);
		s.setColor(GOLD);
		s.setStroke(new BasicStroke(2f));
		s.drawLine(9, 13, 13, 9);
		s.setColor(DARK_GOLD);
		s.drawLine(12, 12, 14, 14);
		s.dispose();
	}
}
