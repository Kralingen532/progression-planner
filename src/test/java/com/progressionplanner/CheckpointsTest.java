package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for the checkpoints: the quests and diaries a plan was made for, and how close each one is.
 */
public class CheckpointsTest
{
	private static Checkpoints.Player player(int level)
	{
		Checkpoints.Player player = new Checkpoints.Player();
		for (Skill skill : Skill.values())
		{
			if (skill != Skill.OVERALL)
			{
				player.skillXp.put(skill, Experience.getXpForLevel(level));
			}
		}
		return player;
	}

	private static Requirements.Progress progress(String... finished)
	{
		Requirements.Progress progress = new Requirements.Progress();
		progress.finished.addAll(List.of(finished));
		return progress;
	}

	private static Checkpoints.Checkpoint judge(String key, Checkpoints.Player player)
	{
		return Checkpoints.judge(Requirements.get(key), player);
	}

	@Test
	public void everyLevelThereIsReady()
	{
		Checkpoints.Checkpoint lunar = judge("LUNAR_DIPLOMACY", player(99));
		assertEquals(Checkpoints.Status.READY, lunar.status);
		assertEquals("levels ready", lunar.statusText());
	}

	@Test
	public void missingLevelsAreListedWithTheXpLeft()
	{
		Checkpoints.Player player = player(60);
		Checkpoints.Checkpoint lunar = judge("LUNAR_DIPLOMACY", player);
		// Lunar Diplomacy: 65 Magic and 61 Crafting are above 60 (in the game's skill order)
		assertEquals(Checkpoints.Status.SKILLS_LEFT, lunar.status);
		assertEquals(List.of(Plan.name(Skill.MAGIC) + " 5", Plan.name(Skill.CRAFTING) + " 1"), lunar.skillsLeft);
		assertEquals("2 skills left", lunar.statusText());
		assertEquals(Experience.getXpForLevel(61) + Experience.getXpForLevel(65) - 2L * Experience.getXpForLevel(60),
			lunar.xpLeft);
	}

	@Test
	public void questsToDoFirstAreNamedOnceKnown()
	{
		Checkpoints.Player player = player(99);
		player.progress = progress("LOST_CITY", "RUNE_MYSTERIES", "SHILO_VILLAGE");
		Checkpoints.Checkpoint lunar = judge("LUNAR_DIPLOMACY", player);
		assertEquals(Checkpoints.Status.DO_FIRST, lunar.status);
		assertEquals(List.of("The Fremennik Trials"), lunar.first);

		player.progress.finished.add("THE_FREMENNIK_TRIALS");
		assertEquals(Checkpoints.Status.READY, judge("LUNAR_DIPLOMACY", player).status);
	}

	@Test
	public void aQuestThatOnlyHasToBeStartedIsEnoughWhenStarted()
	{
		Checkpoints.Player player = player(99);
		player.progress = progress("ENLIGHTENED_JOURNEY", "THE_HAND_IN_THE_SAND", "TOWER_OF_LIFE", "UNDERGROUND_PASS",
			"WATCHTOWER");
		// Sea Slug only has to be started for the Ardougne Medium Diary
		assertEquals(Checkpoints.Status.DO_FIRST, judge("Ardougne Medium Diary", player).status);
		player.progress.started.add("SEA_SLUG");
		assertEquals(Checkpoints.Status.READY, judge("Ardougne Medium Diary", player).status);
	}

	@Test
	public void combatLevelAndQuestPointsCount()
	{
		// Dream Mentor needs combat level 85
		Checkpoints.Checkpoint mentor = judge("DREAM_MENTOR", player(40));
		assertEquals(Checkpoints.Status.DO_FIRST, mentor.status);
		assertTrue(mentor.first.contains("combat level 85"));
		assertEquals(Checkpoints.Status.READY, judge("DREAM_MENTOR", player(99)).status);

		// Dragon Slayer I needs 32 quest points; not known yet means not judged
		Checkpoints.Player player = player(1);
		assertEquals(Checkpoints.Status.READY, judge("DRAGON_SLAYER_I", player).status);
		player.questPoints = 20;
		Checkpoints.Checkpoint dragon = judge("DRAGON_SLAYER_I", player);
		assertEquals(Checkpoints.Status.DO_FIRST, dragon.status);
		assertEquals(List.of("32 quest points"), dragon.first);
		player.questPoints = 32;
		assertEquals(Checkpoints.Status.READY, judge("DRAGON_SLAYER_I", player).status);
	}

	@Test
	public void aBoostCountsOnlyWithTheSetting()
	{
		// Eadgar's Ruse: 31 Herblore, boostable (a botanical pie gives 4)
		Checkpoints.Player player = player(1);
		player.skillXp.put(Skill.HERBLORE, Experience.getXpForLevel(27));
		assertEquals(Checkpoints.Status.SKILLS_LEFT, judge("EADGARS_RUSE", player).status);
		player.boosts = true;
		Checkpoints.Checkpoint ruse = judge("EADGARS_RUSE", player);
		assertEquals(Checkpoints.Status.READY, ruse.status);
		assertTrue(ruse.withBoost);
		assertEquals("ready (boost)", ruse.statusText());
	}

	@Test
	public void doneQuestsAreLeftOutOfTheNextOnes()
	{
		Checkpoints.Player player = player(60);
		player.progress = progress("COOKS_ASSISTANT");
		List<Checkpoints.Checkpoint> all = Checkpoints.of(List.of("COOKS_ASSISTANT", "LUNAR_DIPLOMACY", "DREAM_MENTOR",
			"EADGARS_RUSE", "NOT_A_QUEST"), player);
		// The plan's own four first (the unknown key left out), then the quests to do before them
		assertTrue(all.size() > 4);
		assertEquals("EADGARS_RUSE", all.get(3).item.key);
		assertEquals(Checkpoints.Status.DONE, all.get(0).status);

		List<Checkpoints.Checkpoint> next = Checkpoints.next(all, 3);
		assertEquals(3, next.size());
		for (Checkpoints.Checkpoint checkpoint : next)
		{
			assertFalse(checkpoint.status == Checkpoints.Status.DONE);
		}
		// Levels ready first, then what needs something first, then the least XP left
		for (int i = 1; i < next.size(); i++)
		{
			assertTrue(next.get(i - 1).status.ordinal() <= next.get(i).status.ordinal());
		}
		assertEquals(1, Checkpoints.next(all, 1).size());
	}

	@Test
	public void questsToDoFirstBecomeCheckpointsAsFarBackAsItGoes()
	{
		Checkpoints.Player player = player(99);
		// Nothing known yet: only the plan's own quest
		assertEquals(1, Checkpoints.of(List.of("DREAM_MENTOR"), player).size());

		// Dream Mentor needs Eadgar's Ruse and Lunar Diplomacy; Lunar Diplomacy needs The Fremennik Trials and more
		player.progress = progress("LOST_CITY", "RUNE_MYSTERIES", "SHILO_VILLAGE", "DRUIDIC_RITUAL",
			"TROLL_STRONGHOLD", "EADGARS_RUSE");
		List<Checkpoints.Checkpoint> all = Checkpoints.of(List.of("DREAM_MENTOR"), player);
		List<String> keys = new java.util.ArrayList<>();
		for (Checkpoints.Checkpoint checkpoint : all)
		{
			keys.add(checkpoint.item.key);
		}
		assertEquals("DREAM_MENTOR", keys.get(0));
		assertTrue(keys.contains("LUNAR_DIPLOMACY"));
		assertTrue(keys.contains("THE_FREMENNIK_TRIALS"));
		// Done quests are not added, and none twice
		assertFalse(keys.contains("EADGARS_RUSE"));
		assertEquals(keys.size(), new java.util.HashSet<>(keys).size());
		// What can be done now comes first: The Fremennik Trials has nothing left before it
		Checkpoints.Checkpoint first = Checkpoints.next(all, 1).get(0);
		assertEquals(Checkpoints.Status.READY, first.status);
		assertFalse(first.item.key.equals("DREAM_MENTOR"));
	}

	@Test
	public void levelsMetAndCountsToward()
	{
		Checkpoints.Player player = player(60);
		List<Checkpoints.Checkpoint> all = Checkpoints.of(List.of("LUNAR_DIPLOMACY", "EADGARS_RUSE"), player);
		assertEquals(List.of("EADGARS_RUSE"), Checkpoints.levelsMet(all));
		// A Magic goal from 60 helps toward Lunar Diplomacy (65 Magic); a Herblore goal does not (5 and 31 are below)
		assertEquals(List.of("Lunar Diplomacy"), Checkpoints.countsToward(all, Skill.MAGIC, 60, false));
		assertTrue(Checkpoints.countsToward(all, Skill.HERBLORE, 60, false).isEmpty());
		assertEquals(2, Checkpoints.levelsReady(Checkpoints.of(List.of("LUNAR_DIPLOMACY", "EADGARS_RUSE"), player(99))));
	}

	@Test
	public void combatLevelIsWorkedOutLikeTheGame()
	{
		assertEquals(126, Checkpoints.combatLevel(99, 99, 99, 99, 99, 99, 99));
		assertEquals(3, Checkpoints.combatLevel(1, 1, 1, 10, 1, 1, 1));
		// A pure ranger: 1 attack and strength, 99 ranged, 45 defence, 99 hitpoints, 52 prayer
		assertEquals(Checkpoints.combatLevel(1, 1, 45, 99, 1, 99, 52), 90);
	}

	@Test
	public void ironmenAreJudgedByTheirOwnLevels()
	{
		// Falador Medium: an ironman needs 47 Farming (to grow a watermelon), others do not
		Checkpoints.Player player = player(46);
		player.skillXp.put(Skill.AGILITY, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.CRAFTING, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.DEFENCE, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.FIREMAKING, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.MINING, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.PRAYER, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.SLAYER, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.STRENGTH, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.THIEVING, Experience.getXpForLevel(99));
		player.skillXp.put(Skill.WOODCUTTING, Experience.getXpForLevel(99));
		player.progress = new Requirements.Progress();
		player.progress.finished.addAll(Requirements.get("Falador Medium Diary").prereqs);
		boolean normalReady = judge("Falador Medium Diary", player).status != Checkpoints.Status.SKILLS_LEFT;
		player.progress.ironman = true;
		Checkpoints.Checkpoint iron = judge("Falador Medium Diary", player);
		assertTrue(normalReady);
		assertEquals(Checkpoints.Status.SKILLS_LEFT, iron.status);
		assertTrue(iron.skillsLeft.contains(Plan.name(Skill.FARMING) + " 1"));
	}

	@Test
	public void onlyQuestAndDiaryMessagesReadTheQuestsAgain()
	{
		assertTrue(ProgressionPlannerPlugin.completesQuestOrDiary(
			"Congratulations, you've completed a quest: <col=ff0000>Cook's Assistant</col>"));
		assertTrue(ProgressionPlannerPlugin.completesQuestOrDiary(
			"Congratulations! You have completed all of the easy tasks in the Ardougne area. Speak to Two-pints."));
		assertFalse(ProgressionPlannerPlugin.completesQuestOrDiary(
			"Congratulations, you've just advanced your Mining level. You are now level 60."));
		assertFalse(ProgressionPlannerPlugin.completesQuestOrDiary(
			"Well done! You have completed an easy task in the Ardougne area."));
		assertFalse(ProgressionPlannerPlugin.completesQuestOrDiary(null));
	}

	@Test
	public void focusPutsTheQuestsToDoFirstInFront()
	{
		Checkpoints.Player player = player(10);
		player.progress = progress();
		List<Plan.Focus> focus = Checkpoints.focus(Checkpoints.of(List.of("REGICIDE"), player), player);
		// Regicide needs Underground Pass (Ranged 25) first; Biohazard and Plague City need no level
		assertEquals(2, focus.size());
		assertEquals("UNDERGROUND_PASS", focus.get(0).key);
		assertEquals(25, (int) focus.get(0).levels.get(Skill.RANGED));
		assertEquals("REGICIDE", focus.get(1).key);
		assertEquals(56, (int) focus.get(1).levels.get(Skill.AGILITY));
	}

	@Test
	public void focusLeavesOutWhatIsDone()
	{
		Checkpoints.Player player = player(10);
		player.progress = progress("UNDERGROUND_PASS", "BIOHAZARD", "PLAGUE_CITY");
		List<Plan.Focus> focus = Checkpoints.focus(Checkpoints.of(List.of("REGICIDE"), player), player);
		assertEquals(1, focus.size());
		assertEquals("REGICIDE", focus.get(0).key);
	}
}
