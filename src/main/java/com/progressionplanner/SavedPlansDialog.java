package com.progressionplanner;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Window;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/**
 * The "Saved plans" window: save the current plan under a name, use a saved plan again, or delete one. Share a plan
 * with a code: "Copy code" puts it on the clipboard, "Import code" saves a plan from a code someone gave you.
 */
final class SavedPlansDialog
{
	private SavedPlansDialog()
	{
	}

	static void show(Component parent, ProgressionPlannerPlugin plugin, PanelData data)
	{
		Window owner = SwingUtilities.getWindowAncestor(parent);
		JDialog dialog = new JDialog(owner, "Saved plans", JDialog.ModalityType.APPLICATION_MODAL);

		DefaultListModel<String> model = new DefaultListModel<>();
		List<DataStore.SavedPlan> entries = new ArrayList<>();
		JList<String> list = new JList<>(model);
		// Names are typed by players: shown as plain text, never as html
		DefaultListCellRenderer renderer = new DefaultListCellRenderer();
		renderer.putClientProperty("html.disable", Boolean.TRUE);
		list.setCellRenderer(renderer);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		// Only a message when there are no saved plans yet
		JLabel details = new JLabel(" ");
		Runnable refresh = () ->
		{
			entries.clear();
			entries.addAll(plugin.savedPlans());
			model.clear();
			for (DataStore.SavedPlan entry : entries)
			{
				model.addElement(entry.name + "  (" + entry.plan.target.size() + " skills, saved "
					+ Ui.date(Instant.ofEpochMilli(entry.savedAt).atZone(ZoneId.systemDefault()).toLocalDate()) + ")");
			}
			details.setText(entries.isEmpty() ? "No saved plans yet." : " ");
		};

		JButton save = new JButton("Save current plan");
		save.setEnabled(data.plan != null);
		save.addActionListener(e ->
		{
			String name = Ui.askName(dialog, "Save plan", data.plan == null ? null : data.plan.name);
			if (name != null && !name.isEmpty())
			{
				if (!plugin.saveCurrentPlan(name))
				{
					fullMessage(dialog);
				}
				refresh.run();
			}
		});

		JButton use = new JButton("Use");
		use.addActionListener(e ->
		{
			DataStore.SavedPlan entry = selected(list, entries);
			if (entry != null && JOptionPane.showConfirmDialog(dialog, "Use \"" + entry.name + "\" as your plan? "
				+ "It replaces your current goals (goals you reached stay in the History tab).", "Use plan", JOptionPane.OK_CANCEL_OPTION)
				== JOptionPane.OK_OPTION)
			{
				plugin.useSavedPlan(entry);
				dialog.dispose();
			}
		});

		JButton delete = new JButton("Delete");
		delete.addActionListener(e ->
		{
			DataStore.SavedPlan entry = selected(list, entries);
			if (entry != null && Ui.confirmDelete(dialog, "\"" + entry.name + "\""))
			{
				plugin.deleteSavedPlan(entry.name);
				refresh.run();
			}
		});

		JButton copy = new JButton("Copy code");
		copy.setToolTipText("Copy a code of this plan to share it: its levels, methods and quests, not your progress");
		copy.addActionListener(e ->
		{
			DataStore.SavedPlan entry = selected(list, entries);
			if (entry == null)
			{
				JOptionPane.showMessageDialog(dialog, "Pick a saved plan first.", "Copy code",
					JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
				.setContents(new java.awt.datatransfer.StringSelection(plugin.shareCode(entry.plan)), null);
			details.setText("Code of \"" + entry.name + "\" copied. Paste it to share the plan.");
		});

		JButton importCode = new JButton("Import code");
		importCode.setToolTipText("Save a plan from a code someone shared; its goals start at your own levels");
		importCode.addActionListener(e ->
		{
			if (data.skillXp.isEmpty())
			{
				JOptionPane.showMessageDialog(dialog, "Log in first, so the plan can start at your levels.",
					"Import code", JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			String code = JOptionPane.showInputDialog(dialog, "Paste the plan code:", "Import code",
				JOptionPane.PLAIN_MESSAGE);
			if (code == null || code.isBlank())
			{
				return;
			}
			Plan shared = plugin.readShareCode(code);
			if (shared == null)
			{
				JOptionPane.showMessageDialog(dialog, "That is not a plan code.", "Import code",
					JOptionPane.WARNING_MESSAGE);
				return;
			}
			String name = Ui.askName(dialog, "Import code", shared.name);
			if (name == null || name.isEmpty())
			{
				return;
			}
			plugin.importSharedPlan(name, shared, saved ->
			{
				if (saved == null)
				{
					JOptionPane.showMessageDialog(dialog, "You already have every level of this plan.", "Import code",
						JOptionPane.INFORMATION_MESSAGE);
					return;
				}
				if (!saved)
				{
					fullMessage(dialog);
				}
				refresh.run();
				if (saved)
				{
					details.setText("\"" + DataStore.cleanName(name) + "\" saved. Pick it and press Use to start it.");
				}
			});
		});

		JPanel buttons = new JPanel(new GridLayout(0, 2, 6, 6));
		buttons.add(save);
		buttons.add(use);
		buttons.add(copy);
		buttons.add(importCode);
		buttons.add(delete);
		JButton close = new JButton("Close");
		close.addActionListener(e -> dialog.dispose());
		buttons.add(close);

		JScrollPane scroll = new JScrollPane(list);
		scroll.setPreferredSize(new Dimension(360, 180));
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		content.add(scroll, BorderLayout.NORTH);
		content.add(details, BorderLayout.CENTER);
		content.add(buttons, BorderLayout.SOUTH);

		refresh.run();
		dialog.setContentPane(content);
		dialog.pack();
		dialog.setLocationRelativeTo(parent);
		dialog.setVisible(true);
	}

	private static DataStore.SavedPlan selected(JList<String> list, List<DataStore.SavedPlan> entries)
	{
		int index = list.getSelectedIndex();
		return index < 0 || index >= entries.size() ? null : entries.get(index);
	}

	private static void fullMessage(Component parent)
	{
		JOptionPane.showMessageDialog(parent, "You can keep up to " + DataStore.MAX_SAVED_PLANS + " saved plans. "
			+ "Delete one first.", "Saved plans", JOptionPane.INFORMATION_MESSAGE);
	}
}
