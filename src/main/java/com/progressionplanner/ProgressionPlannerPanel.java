package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.HierarchyEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/**
 * The side panel with three tabs: Plan (your plan and its goals), History (your plans and the goals reached in them;
 * can be turned off) and WOM (data from Wise Old Man, only when that is switched on). The New plan, Clear plan and
 * Saved plans buttons stay at the bottom of the Plan tab.
 */
@Slf4j
class ProgressionPlannerPanel extends PluginPanel
{
	private enum Tab
	{
		GOALS("Plan"),
		HISTORY("History"),
		WOM("WOM");

		private final String label;

		Tab(String label)
		{
			this.label = label;
		}
	}

	private final ProgressionPlannerPlugin plugin;
	private final WomView womView;
	private final GoalsView goalsView;
	private final HistoryView historyView;
	private final JToggleButton[] tabButtons = new JToggleButton[Tab.values().length];
	private final JPanel content = Ui.column();
	private final JPanel tabs;

	private Tab current = Tab.GOALS;
	private PanelData data;
	// The layout and the live numbers of the newest data, and of what is on screen now: when the layout is the same,
	// only the numbers at the top of the Plan tab are built again
	private String dataStructure;
	private String dataLive;
	private String renderedStructure;
	private String renderedLive;
	// The last drawing problem logged (see logProblem); null after a successful draw
	private String lastProblem;

	// "Plan", always at the bottom of the panel on the Plan tab: one menu with New plan, Saved plans, Save current
	// plan, Rename plan and Clear plan
	private final JButton planButton = Ui.button("Plan menu", null);
	private final JPanel buttons = new JPanel(new BorderLayout(0, 2));

	ProgressionPlannerPanel(ProgressionPlannerPlugin plugin, SkillIconManager icons)
	{
		// Not wrapped in RuneLite's scroll pane: the content scrolls, the plan button stays at the bottom
		super(false);
		this.plugin = plugin;
		this.womView = new WomView(plugin, icons);
		this.goalsView = new GoalsView(plugin, icons);
		goalsView.setAfterDrag(this::showNewest);
		this.historyView = new HistoryView(plugin, icons);
		historyView.setRebuild(this::render);

		tabs = new JPanel(new GridLayout(1, 0, 2, 0));
		tabs.setOpaque(false);
		ButtonGroup group = new ButtonGroup();
		for (Tab tab : Tab.values())
		{
			JToggleButton button = new JToggleButton(tab.label);
			button.setFont(Ui.font(Font.BOLD, -1.5f));
			button.setFocusable(false);
			button.setMargin(new Insets(2, 1, 2, 1));
			button.setSelected(tab == current);
			button.addActionListener(e ->
			{
				current = tab;
				if (tab == Tab.WOM)
				{
					plugin.womTabOpened();
				}
				render();
			});
			group.add(button);
			tabs.add(button);
			tabButtons[tab.ordinal()] = button;
		}

		setLayout(new BorderLayout(0, 6));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		add(tabs, BorderLayout.NORTH);

		// Always exactly as wide as the panel, so nothing sticks out on the right
		JPanel top = new FitWidth();
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.add(content, BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(top, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);
		add(scroll, BorderLayout.CENTER);

		planButton.setToolTipText("New plan, saved plans, rename or clear your plan");
		planButton.setForeground(Ui.ORANGE);
		planButton.addActionListener(e ->
		{
			JPopupMenu menu = planMenu();
			menu.show(planButton, 0, -menu.getPreferredSize().height);
		});
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(planButton, BorderLayout.CENTER);
		add(buttons, BorderLayout.SOUTH);

		// While hidden, the plugin makes no new data for it; when it comes into view it asks for fresh data and
		// shows what it has meanwhile
		addHierarchyListener(e ->
		{
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
			{
				visible = isShowing();
				if (visible)
				{
					showNewest();
					plugin.requestPanelRefresh();
				}
			}
		});
	}

	// Whether the panel is on screen (set on Swing's thread, read on the client thread)
	private volatile boolean visible;

	/**
	 * Whether the panel is on screen: only then is new data made for it every tick.
	 */
	boolean wantsData()
	{
		return visible;
	}

	/**
	 * New data for the panel. Only built again when something it shows has changed, and only while the panel is
	 * open (otherwise when it is opened).
	 */
	void update(PanelData newData)
	{
		// Made on the client thread (see ProgressionPlannerPlugin.refreshPanel), where the goals change
		String structure = newData.structureFingerprint();
		String live = newData.liveFingerprint();
		SwingUtilities.invokeLater(() ->
		{
			data = newData;
			dataStructure = structure;
			dataLive = live;
			if (isShowing())
			{
				showNewest();
			}
		});
	}

	/**
	 * Brings the screen up to date with the newest data, doing as little as possible.
	 */
	private void showNewest()
	{
		// Not while an upcoming goal is being dragged: that would take the row away under the mouse
		if (dataStructure == null || goalsView.dragging()
			|| dataStructure.equals(renderedStructure) && dataLive.equals(renderedLive))
		{
			return;
		}
		// Only the numbers changed (you are training): the Plan tab is built again without rebuilding the panel
		try
		{
			if (dataStructure.equals(renderedStructure) && current == Tab.GOALS && goalsView.refreshLive(data))
			{
				renderedLive = dataLive;
				lastProblem = null;
				return;
			}
		}
		catch (RuntimeException e)
		{
			logProblem("Could not update the Plan tab", e);
		}
		render();
	}

	/**
	 * Logs a drawing problem once: the panel is refreshed every game tick, and the same problem would otherwise fill
	 * RuneLite's log. Logged again only after a successful draw, or when it is another problem.
	 */
	private void logProblem(String what, RuntimeException e)
	{
		String problem = what + ": " + e;
		if (problem.equals(lastProblem))
		{
			log.debug("{} (again)", what);
			return;
		}
		lastProblem = problem;
		log.warn(what, e);
	}

	private void render()
	{
		// The WOM tab only shows when Wise Old Man is switched on, the History tab unless it is turned off; with one
		// tab left the tab bar is hidden
		boolean wom = data != null && data.womEnabled;
		boolean history = data == null || data.showCompleted;
		tabButtons[Tab.WOM.ordinal()].setVisible(wom);
		tabButtons[Tab.HISTORY.ordinal()].setVisible(history);
		tabs.setVisible(wom || history);
		if (!wom && current == Tab.WOM || !history && current == Tab.HISTORY)
		{
			current = Tab.GOALS;
			tabButtons[Tab.GOALS.ordinal()].setSelected(true);
		}
		renderedStructure = dataStructure;
		renderedLive = dataLive;

		buttons.setVisible(current == Tab.GOALS);
		content.removeAll();
		if (data != null)
		{
			try
			{
				content.add(current == Tab.WOM ? womView.build(data)
					: current == Tab.HISTORY ? historyView.build(data) : goalsView.build(data));
				lastProblem = null;
			}
			catch (RuntimeException e)
			{
				// Unexpected data must not leave an empty panel: say so, and put the details in RuneLite's log
				logProblem("Could not show the " + current.label + " tab", e);
				content.removeAll();
				content.add(Ui.card(Ui.note("Something went wrong showing this tab. If it keeps happening, use "
					+ "Clear plan below, or report it with RuneLite's log file.")));
			}
		}
		content.revalidate();
		content.repaint();
	}

	/**
	 * The Plan menu: New plan and Saved plans always; with a plan also Save current plan, Rename plan and Clear plan.
	 */
	private JPopupMenu planMenu()
	{
		JPopupMenu menu = new JPopupMenu();
		boolean hasPlan = data != null && data.plan != null;
		menu.add(menuItem("New plan", "Make a new plan: levels to reach; the plugin makes small goals to get there",
			() ->
			{
				if (data != null && confirmChangePlan(data))
				{
					goalsView.openPlanDialog(planButton, data);
				}
			}));
		if (data != null && data.plan != null && !data.planComplete)
		{
			menu.add(menuItem("Edit plan", "Change levels, methods or skills of your plan; what you reached stays",
				() -> goalsView.openEditDialog(planButton, data)));
		}
		menu.add(menuItem("Saved plans", "Plans you saved, to use again", () ->
		{
			if (data != null)
			{
				SavedPlansDialog.show(planButton, plugin, data);
			}
		}));
		if (hasPlan)
		{
			menu.add(menuItem("Save current plan", "Keep this plan, with what is left of it, to use again later",
				() ->
				{
					String name = Ui.askName(planButton, "Save plan", data.plan.name);
					if (name != null && !name.isEmpty() && !plugin.saveCurrentPlan(name))
					{
						JOptionPane.showMessageDialog(planButton, "You can keep up to " + DataStore.MAX_SAVED_PLANS
							+ " saved plans. Delete one under Saved plans first.", "Save plan",
							JOptionPane.INFORMATION_MESSAGE);
					}
				}));
			menu.addSeparator();
			menu.add(menuItem("Rename plan", "Give your plan another name", () ->
			{
				String name = Ui.askName(planButton, "Rename plan", data.plan.name);
				if (name != null)
				{
					plugin.renamePlan(name);
				}
			}));
			JMenuItem clear = menuItem("Clear plan", "Delete your plan and its open goals; goals you reached stay in the History tab",
				() ->
				{
					int answer = JOptionPane.showConfirmDialog(planButton,
						"<html><body style='width: 260px'>Delete your plan? The progress of your current goals is "
							+ "lost. Goals you reached stay in the History tab.<br><br>Tip: save your plan first, to use it again "
							+ "later.</body></html>", "Clear plan", JOptionPane.OK_CANCEL_OPTION,
						JOptionPane.WARNING_MESSAGE);
					if (answer == JOptionPane.OK_OPTION)
					{
						plugin.clearPlan();
					}
				});
			clear.setForeground(Ui.RED);
			menu.add(clear);
		}
		return menu;
	}

	private static JMenuItem menuItem(String text, String tooltip, Runnable action)
	{
		JMenuItem item = new JMenuItem(text);
		if (tooltip != null)
		{
			item.setToolTipText(tooltip);
		}
		item.addActionListener(e -> action.run());
		return item;
	}

	/**
	 * "Plan levels" from the quest list or diary tab: the New plan window with that quest or diary chosen, after the
	 * warning when it would replace a plan. Nothing to plan when it is done or every level is already there.
	 */
	void planFor(Requirements.Item item, Requirements.Progress progress)
	{
		if (data == null)
		{
			return;
		}
		String message = null;
		if (progress.finished.contains(item.key))
		{
			message = "You have already done " + item.name() + ".";
		}
		else
		{
			boolean needed = Requirements.needsLevels(List.of(item), progress, data.questBoosts, data.skillXp);
			if (!needed)
			{
				message = "You already have every level for " + item.name() + ".";
			}
		}
		if (message != null)
		{
			JOptionPane.showMessageDialog(planButton, message, "Plan levels", JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		if (confirmChangePlan(data))
		{
			goalsView.openPlanDialog(planButton, data, progress, item);
		}
	}

	/**
	 * Before New plan, when you already have a plan: a new plan replaces it (and the progress of its current goals),
	 * with the choice to save it first. False when cancelled.
	 */
	private boolean confirmChangePlan(PanelData data)
	{
		if (data.plan == null || data.planComplete)
		{
			return true;
		}
		String[] options = {"Save plan first", "Replace plan", "Cancel"};
		int answer = JOptionPane.showOptionDialog(planButton,
			"<html><body style='width: 300px'>A new plan replaces your current plan and the progress of your "
				+ "current goals. Goals you reached stay in the History tab.<br><br>Save your current plan first to use it again later "
				+ "from Saved plans.</body></html>",
			"New plan", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
		if (answer == 1)
		{
			return true;
		}
		if (answer != 0)
		{
			return false;
		}
		String name = Ui.askName(planButton, "Save plan", data.plan.name);
		if (name == null || name.isEmpty())
		{
			return false;
		}
		if (!plugin.saveCurrentPlan(name))
		{
			JOptionPane.showMessageDialog(planButton, "You can keep up to " + DataStore.MAX_SAVED_PLANS
				+ " saved plans. Delete one under Saved plans first.", "Save plan", JOptionPane.INFORMATION_MESSAGE);
			return false;
		}
		return true;
	}

	/**
	 * A panel inside the scroll pane that always has the width of the visible area: wide content (a long list
	 * entry, a drop-down) is squeezed instead of being cut off on the right.
	 */
	private static final class FitWidth extends JPanel implements Scrollable
	{
		FitWidth()
		{
			super(new BorderLayout());
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
		{
			return visible.height;
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}
	}
}
