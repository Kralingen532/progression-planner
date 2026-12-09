package com.progressionplanner;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;

/**
 * Which quests and diaries the player has done, read from the game, and the "Plan levels" right-click option in
 * the quest list and the achievement diary tab that uses it.
 */
@Slf4j
final class QuestProgress
{
	private static final String[] DIARY_TIERS = {"Easy", "Medium", "Hard", "Elite"};

	private final Client client;
	private final ClientThread clientThread;
	private final ProgressionPlannerConfig config;
	// Owned by the plugin, read here
	private final Map<Skill, Integer> skillXp;
	// What "Plan levels" does when clicked (on the Swing thread): open New plan for that quest or diary
	private final BiConsumer<Requirements.Item, Requirements.Progress> planFor;

	// Read at login and whenever New plan or Plan levels reads it again; null before
	private volatile Requirements.Progress known;

	QuestProgress(Client client, ClientThread clientThread, ProgressionPlannerConfig config,
		Map<Skill, Integer> skillXp, BiConsumer<Requirements.Item, Requirements.Progress> planFor)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.config = config;
		this.skillXp = skillXp;
		this.planFor = planFor;
	}

	/**
	 * Forgets what was read (after logging out: the next account may be another one).
	 */
	void forget()
	{
		known = null;
	}

	/**
	 * Reads which quests and diaries are done (on the client thread, because RuneLite reads quest states with a
	 * game script) and hands the result to the Swing thread.
	 */
	void load(Consumer<Requirements.Progress> then)
	{
		clientThread.invokeLater(() ->
		{
			Requirements.Progress progress = new Requirements.Progress();
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				progress.ironman = client.getVarbitValue(VarbitID.IRONMAN) > 0;
				progress.questPoints = client.getVarpValue(VarPlayerID.QP);
				for (Requirements.Item item : Requirements.all())
				{
					if (item.isDiary())
					{
						if (client.getVarbitValue(item.varbit) == 1)
						{
							progress.finished.add(item.key);
						}
						continue;
					}
					QuestState state;
					try
					{
						state = item.quest.getState(client);
					}
					catch (RuntimeException e)
					{
						log.debug("Could not read the state of {}", item.key, e);
						continue;
					}
					if (state == QuestState.FINISHED)
					{
						progress.finished.add(item.key);
					}
					else if (state == QuestState.IN_PROGRESS)
					{
						progress.started.add(item.key);
					}
				}
				known = progress;
			}
			SwingUtilities.invokeLater(() -> then.accept(progress));
		});
	}

	/**
	 * "Plan levels" in the quest list (on a quest) and in the achievement diary tab (one per tier not done yet). It
	 * opens New plan with the levels that quest or diary needs.
	 */
	void addMenuEntries(MenuEntryAdded event)
	{
		int widget = event.getActionParam1();
		String option = event.getOption();
		if (widget == InterfaceID.Questlist.LIST && "Read journal:".equals(option))
		{
			addMenuEntry(Requirements.byName(event.getTarget().replaceAll("<[^>]*>", "").trim()));
		}
		else if (widget == InterfaceID.AreaTask.TASKBOX && option.startsWith("Open "))
		{
			// "Open Ardougne Journal" -> "Ardougne Easy Diary", "Ardougne Medium Diary", ...
			String area = option.replaceAll("<[^>]*>", "").replace("Open ", "").replace("Journal", "").trim();
			for (String tier : DIARY_TIERS)
			{
				Requirements.Item diary = Requirements.byName(area + " " + tier + " Diary");
				if (diary != null && client.getVarbitValue(diary.varbit) != 1)
				{
					addMenuEntry(diary);
				}
			}
		}
	}

	private void addMenuEntry(Requirements.Item item)
	{
		// Left out when it is done or you already have every level for it: nothing to plan
		Requirements.Progress done = known;
		if (item == null || done != null && (done.finished.contains(item.key)
			|| !Requirements.needsLevels(List.of(item), done, config.questBoosts(), skillXp)))
		{
			return;
		}
		client.createMenuEntry(-1)
			.setOption("Plan levels")
			.setTarget("<col=ff9040>" + item.name() + "</col>")
			.setType(MenuAction.RUNELITE)
			.onClick(entry -> load(progress -> planFor.accept(item, progress)));
	}
}
