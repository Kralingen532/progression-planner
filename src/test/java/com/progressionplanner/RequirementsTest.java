package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for the quest and diary requirements.
 */
public class RequirementsTest
{
	private static Map<Skill, Integer> levels(Requirements.Progress progress, boolean boosts, String... keys)
	{
		List<Requirements.Item> items = new ArrayList<>();
		for (String key : keys)
		{
			items.add(Requirements.get(key));
		}
		return Requirements.levels(items, progress, boosts);
	}

	@Test
	public void everyItemIsUniqueAndItsPrerequisitesAreKnown()
	{
		Set<String> keys = new HashSet<>();
		for (Requirements.Item item : Requirements.all())
		{
			assertTrue(item.key, keys.add(item.key));
			assertFalse(item.key, item.prereqs.contains(item.key));
		}
		assertTrue(keys.size() > 200);
		assertNotNull(Requirements.get("Ardougne Easy Diary"));
		assertNotNull(Requirements.get("DRAGON_SLAYER_II"));
	}

	@Test
	public void prerequisiteQuestsCount()
	{
		Requirements.Progress progress = new Requirements.Progress();
		// Monkey Madness II needs 69 Slayer itself, and Watchtower (first) needs 25 Agility, 15 Herblore, ...
		Map<Skill, Integer> levels = levels(progress, false, "MONKEY_MADNESS_II");
		assertEquals(69, (int) levels.get(Skill.SLAYER));
		assertTrue(levels.containsKey(Skill.HERBLORE));
	}

	@Test
	public void finishedOrStartedPrerequisitesDoNotCount()
	{
		Requirements.Progress progress = new Requirements.Progress();
		Map<Skill, Integer> all = levels(progress, false, "RECIPE_FOR_DISASTER");
		for (String key : Requirements.get("RECIPE_FOR_DISASTER").prereqs)
		{
			progress.finished.add(key);
		}
		Map<Skill, Integer> own = levels(progress, false, "RECIPE_FOR_DISASTER");
		assertTrue(all.size() > own.size());
		assertEquals(70, (int) own.get(Skill.COOKING));
	}

	@Test
	public void ironmenNeedMoreForSomeDiaries()
	{
		Requirements.Progress progress = new Requirements.Progress();
		progress.finished.addAll(Requirements.get("Falador Medium Diary").prereqs);
		assertEquals(23, (int) levels(progress, false, "Falador Medium Diary").get(Skill.FARMING));
		progress.ironman = true;
		assertEquals(47, (int) levels(progress, false, "Falador Medium Diary").get(Skill.FARMING));
	}

	@Test
	public void boostsLowerOnlyBoostableLevels()
	{
		Requirements.Progress progress = new Requirements.Progress();
		progress.finished.addAll(Requirements.get("Falador Medium Diary").prereqs);
		Map<Skill, Integer> plain = levels(progress, false, "Falador Medium Diary");
		Map<Skill, Integer> boosted = levels(progress, true, "Falador Medium Diary");
		// 42 Agility may be boosted with a summer pie (+5); 10 Prayer may not be boosted
		assertEquals(42, (int) plain.get(Skill.AGILITY));
		assertEquals(37, (int) boosted.get(Skill.AGILITY));
		assertEquals(10, (int) boosted.get(Skill.PRAYER));
		assertNull(Requirements.get("No such quest"));
	}

	@Test
	public void listIsFreeThenMembersThenMiniquestsThenDiaries()
	{
		List<Requirements.Item> open = Requirements.open(new Requirements.Progress());
		assertEquals("COOKS_ASSISTANT", open.get(0).key);
		assertEquals("DEMON_SLAYER", open.get(1).key);
		Requirements.Group last = Requirements.Group.FREE;
		int firstMembers = -1;
		for (int i = 0; i < open.size(); i++)
		{
			Requirements.Group group = open.get(i).group();
			assertTrue(group.compareTo(last) >= 0);
			if (group == Requirements.Group.MEMBERS && firstMembers < 0)
			{
				firstMembers = i;
			}
			last = group;
		}
		assertEquals("DRUIDIC_RITUAL", open.get(firstMembers).key);
		assertEquals(Requirements.Group.DIARIES, open.get(open.size() - 1).group());
	}

	@Test
	public void diariesAreFoundByTheirNameInTheGame()
	{
		assertEquals("Ardougne Easy Diary", Requirements.byName("Ardougne Easy Diary").name());
		assertNotNull(Requirements.byName("kourend & kebos elite diary"));
		assertNull(Requirements.byName("Not a diary"));
	}

	@Test
	public void nothingToPlanWhenEveryLevelIsThere()
	{
		Requirements.Item diary = Requirements.byName("Ardougne Hard Diary");
		Map<Skill, Integer> low = new EnumMap<>(Skill.class);
		Map<Skill, Integer> maxed = new EnumMap<>(Skill.class);
		for (Skill skill : Skill.values())
		{
			low.put(skill, 0);
			maxed.put(skill, Experience.getXpForLevel(99));
		}
		Requirements.Progress progress = new Requirements.Progress();
		assertTrue(Requirements.needsLevels(List.of(diary), progress, false, low));
		assertFalse(Requirements.needsLevels(List.of(diary), progress, false, maxed));
	}

	@Test
	public void aStartedQuestThatMustBeFinishedStillCounts()
	{
		// Regicide needs Underground Pass finished: having only started it, its Ranged 25 is still needed
		Requirements.Progress progress = new Requirements.Progress();
		progress.started.add("UNDERGROUND_PASS");
		java.util.Map<net.runelite.api.Skill, Integer> levels =
			Requirements.levels(java.util.List.of(Requirements.get("REGICIDE")), progress, false);
		assertEquals(Integer.valueOf(25), levels.get(net.runelite.api.Skill.RANGED));
		assertEquals(Integer.valueOf(56), levels.get(net.runelite.api.Skill.AGILITY));
	}

	@Test
	public void aQuestThatOnlyHasToBeStartedIsDoneOnceStarted()
	{
		// Curse of the Empty Lord only needs Desert Treasure I started: then none of its levels are needed
		Requirements.Item curse = Requirements.get("CURSE_OF_THE_EMPTY_LORD");
		Requirements.Progress none = new Requirements.Progress();
		assertEquals(Integer.valueOf(50), Requirements.levels(java.util.List.of(curse), none, false)
			.get(net.runelite.api.Skill.MAGIC));
		Requirements.Progress started = new Requirements.Progress();
		started.started.add("DESERT_TREASURE_I");
		assertTrue(Requirements.levels(java.util.List.of(curse), started, false).isEmpty());
		assertTrue(Requirements.done(curse, "DESERT_TREASURE_I", started));
		started.started.add("UNDERGROUND_PASS");
		assertFalse(Requirements.done(Requirements.get("REGICIDE"), "UNDERGROUND_PASS", started));
	}
}
