package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;

/**
 * Shared look of the panel: fonts, colours, small building blocks and number formats.
 */
final class Ui
{
	static final Color CARD = ColorScheme.DARKER_GRAY_COLOR;
	static final Color BORDER = ColorScheme.MEDIUM_GRAY_COLOR;
	// Background of a completed goal
	static final Color COMPLETED = new Color(0x2F4D2F);
	static final Color DIM = new Color(0xA8A8A8);
	static final Color GREEN = new Color(0x5CB85C);
	static final Color RED = new Color(0xD9534F);
	static final Color ORANGE = new Color(0xE8A33D);

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
		.withLocale(Locale.US);
	// Symbols are drawn in this font, because RuneScape's fonts do not have them
	private static final String SYMBOL_FONT = "DejaVu Sans";

	/**
	 * "→" between two levels, or "->" when the panel font does not have the arrow.
	 */
	static final String ARROW = FontManager.getRunescapeFont().canDisplay('→') ? "→" : "->";
	/**
	 * Time left without XP per hour, like the XP Tracker's infinity sign.
	 */
	static final String INFINITY = FontManager.getRunescapeSmallFont().canDisplay('∞') ? "∞" : "-";

	/**
	 * " · " between two parts of a line, or " - " when the panel font does not have the middle dot.
	 */
	static final String DOT = FontManager.getRunescapeSmallFont().canDisplay('\u00B7') ? " \u00B7 " : " - ";

	/**
	 * " – " between two dates, or " - " when the panel font does not have the dash.
	 */
	static final String DASH = FontManager.getRunescapeSmallFont().canDisplay('\u2013') ? " \u2013 " : " - ";

	private Ui()
	{
	}

	// ------------------------------------------------------------------ fonts and text

	/**
	 * RuneLite's own RuneScape fonts, the same as the XP Tracker and the rest of RuneLite: bold, regular, or small
	 * for the smaller texts (delta below -1).
	 */
	static Font font(int style, float delta)
	{
		if (style == Font.BOLD)
		{
			return FontManager.getRunescapeBoldFont();
		}
		return delta < -1f ? FontManager.getRunescapeSmallFont() : FontManager.getRunescapeFont();
	}

	/**
	 * A label with a symbol (a check mark or a fold arrow) that RuneScape's fonts do not have.
	 */
	static JLabel symbol(String symbol, float delta, Color color)
	{
		JLabel label = new JLabel(symbol, SwingConstants.CENTER);
		label.setFont(new Font(SYMBOL_FONT, Font.PLAIN, Math.round(12 + delta)));
		label.setForeground(color);
		return label;
	}

	/**
	 * Text from outside the plugin (Wise Old Man, a name someone typed) made safe to put inside html: "<" and "&" are
	 * shown as themselves instead of being read as html. Swing would otherwise load images and links in it.
	 */
	static String escape(String text)
	{
		if (text == null)
		{
			return "";
		}
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	/**
	 * A label for text from outside the plugin: shown as plain text, never as html.
	 */
	static JLabel plainLabel(String text, int style, float delta, Color color, int alignment)
	{
		JLabel label = label(text, style, delta, color, alignment);
		label.putClientProperty("html.disable", Boolean.TRUE);
		return label;
	}

	static JLabel label(String text, int style, float delta, Color color, int alignment)
	{
		JLabel label = new JLabel(text, alignment);
		label.setFont(font(style, delta));
		label.setForeground(color);
		return label;
	}

	/**
	 * Wrapping text. The width is fixed because a label with html does not wrap by itself.
	 */
	static JLabel note(String text)
	{
		JLabel label = new JLabel("<html><body style='width: 150px'>" + text + "</body></html>");
		label.setFont(font(Font.PLAIN, -1f));
		label.setForeground(DIM);
		return label;
	}

	/**
	 * Text with a black shadow, like RuneLite's overlays and the XP Tracker's bar.
	 */
	static void shadowText(Graphics2D g, String text, int x, int y, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}

	// ------------------------------------------------------------------ building blocks

	static JPanel column()
	{
		JPanel panel = new JPanel(new DynamicGridLayout(0, 1, 0, 2));
		panel.setOpaque(false);
		return panel;
	}

	/**
	 * Adds a new part (a header, or the button at the bottom) to a column, with a little space above it when it does
	 * not come first, so the parts stand apart.
	 */
	static void addSection(JPanel column, JComponent part)
	{
		if (column.getComponentCount() > 0)
		{
			JPanel space = new JPanel();
			space.setOpaque(false);
			space.setPreferredSize(new Dimension(0, 6));
			column.add(space);
		}
		column.add(part);
	}

	/**
	 * A dark card that stacks its content.
	 */
	static JPanel card(JComponent... content)
	{
		JPanel panel = new JPanel(new DynamicGridLayout(0, 1, 0, 3));
		panel.setBackground(CARD);
		panel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		for (JComponent component : content)
		{
			panel.add(component);
		}
		return panel;
	}

	static JPanel rows(JComponent top, JComponent bottom)
	{
		JPanel panel = new JPanel(new GridLayout(2, 1));
		panel.setOpaque(false);
		panel.add(top);
		panel.add(bottom);
		return panel;
	}

	static JPanel columns(JComponent... content)
	{
		JPanel panel = new JPanel(new GridLayout(1, 0, 4, 0));
		panel.setOpaque(false);
		for (JComponent component : content)
		{
			panel.add(component);
		}
		return panel;
	}

	/**
	 * A small caption above a bold value.
	 */
	static JPanel tile(String caption, String value)
	{
		// The value can come from Wise Old Man: shown as plain text
		return rows(
			label(caption, Font.PLAIN, -2f, DIM, SwingConstants.LEFT),
			plainLabel(value, Font.BOLD, 0f, Color.WHITE, SwingConstants.LEFT));
	}

	/**
	 * A framed title strip above a part of the panel.
	 */
	static JPanel header(String title)
	{
		JPanel header = new JPanel(new BorderLayout());
		header.setBackground(CARD);
		header.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(BORDER),
			BorderFactory.createEmptyBorder(3, 6, 3, 6)));
		header.add(label(title.toUpperCase(Locale.ROOT), Font.BOLD, -1f, Color.WHITE, SwingConstants.CENTER),
			BorderLayout.CENTER);
		return header;
	}

	static JButton button(String text, Runnable action)
	{
		JButton button = new JButton(text);
		button.setFont(font(Font.PLAIN, -1f));
		button.setMargin(new Insets(2, 2, 2, 2));
		button.setFocusable(false);
		if (action != null)
		{
			button.addActionListener(e -> action.run());
		}
		return button;
	}

	static JLabel iconLabel()
	{
		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(24, 26));
		icon.setHorizontalAlignment(SwingConstants.CENTER);
		return icon;
	}

	static void setSkillIcon(JLabel label, SkillIconManager icons, Skill skill)
	{
		BufferedImage image = skill == null ? null : icons.getSkillImage(skill);
		if (image != null)
		{
			label.setIcon(new ImageIcon(image));
		}
	}

	/**
	 * Right-click menu on a component and everything inside it, so the menu also opens when the click lands on a
	 * label or a sub-panel.
	 */
	static void attachPopupDeep(JComponent component, Supplier<JPopupMenu> menu)
	{
		component.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				show(e);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				show(e);
			}

			private void show(MouseEvent e)
			{
				if (e.isPopupTrigger())
				{
					menu.get().show(e.getComponent(), e.getX(), e.getY());
				}
			}
		});
		for (Component child : component.getComponents())
		{
			if (child instanceof JComponent)
			{
				attachPopupDeep((JComponent) child, menu);
			}
		}
	}

	/**
	 * Asks the player to confirm before something is deleted.
	 */
	/**
	 * Asks for a name, with a suggestion filled in. Null when cancelled; an empty name is returned as "".
	 */
	static String askName(Component parent, String title, String suggestion)
	{
		Object answer = JOptionPane.showInputDialog(parent, "Name for this plan:", title, JOptionPane.PLAIN_MESSAGE,
			null, null, suggestion == null ? "" : suggestion);
		return answer == null ? null : DataStore.cleanName(answer.toString());
	}

	static boolean confirmDelete(Component parent, String what)
	{
		int answer = JOptionPane.showConfirmDialog(parent, "Are you sure you want to delete " + what + "?",
			"Confirm delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
		return answer == JOptionPane.YES_OPTION;
	}

	// ------------------------------------------------------------------ number formats

	/**
	 * Numbers without commas: 950 stays "950", 1150 becomes "1.1k", 55950 becomes "55.9k", 4300000 becomes "4.3m".
	 * Rounded down, so a number never looks bigger than it is.
	 */
	static String shortNumber(long value)
	{
		if (value < 0)
		{
			return "-" + shortNumber(-value);
		}
		if (value < 1_000)
		{
			return String.valueOf(value);
		}
		if (value < 1_000_000)
		{
			return tenths(value, 1_000) + "k";
		}
		if (value < 1_000_000_000)
		{
			return tenths(value, 1_000_000) + "m";
		}
		return tenths(value, 1_000_000_000) + "b";
	}

	/**
	 * An amount of XP for an XP goal: "250k" for a round amount, otherwise like shortNumber ("12.5k", "1.2m").
	 */
	static String xpAmount(long value)
	{
		if (value >= 1_000 && value < 1_000_000 && value % 1_000 == 0)
		{
			return value / 1_000 + "k";
		}
		return shortNumber(value);
	}

	private static String tenths(long value, long unit)
	{
		long tenths = value / (unit / 10);
		return tenths / 10 + "." + tenths % 10;
	}

	static String date(LocalDate date)
	{
		return DATE.format(date);
	}
}
