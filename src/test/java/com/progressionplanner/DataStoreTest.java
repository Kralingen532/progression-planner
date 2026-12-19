package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for plan codes (Saved plans: Copy code and Paste code).
 */
public class DataStoreTest
{
	private final DataStore store = new DataStore(null, new Gson(), "test");

	@Test
	public void aPlanCodeGivesTheSamePlanBack()
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
		Map<Skill, String> methods = new EnumMap<>(Skill.class);
		xp.put(Skill.MINING, Experience.getXpForLevel(12));
		targets.put(Skill.MINING, 40);
		methods.put(Skill.MINING, Plan.AFK);
		Plan plan = Plan.of(targets, methods, xp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(3), 0);
		plan.name = "Mining for   Motherlode " + "x".repeat(60);

		String code = store.toCode(plan);
		Plan back = store.fromCode(code);

		assertNotNull(back);
		// The name comes along, cleaned and at most 50 characters
		assertEquals("Mining for Motherlode " + "x".repeat(28), back.name);
		assertEquals(plan.queue.size(), back.queue.size());
		assertEquals(40, (int) back.target.get("MINING"));
		assertEquals(plan.queue.get(0).to, back.queue.get(0).to);
	}

	@Test
	public void checkpointsComeAlongAndUnknownOnesAreDropped()
	{
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
		Map<Skill, String> methods = new EnumMap<>(Skill.class);
		xp.put(Skill.MAGIC, Experience.getXpForLevel(50));
		targets.put(Skill.MAGIC, 65);
		methods.put(Skill.MAGIC, Plan.ACTIVE);
		Plan plan = Plan.of(targets, methods, xp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(3), 0);
		plan.sources = new java.util.ArrayList<>(java.util.List.of("LUNAR_DIPLOMACY", "NOT_A_QUEST", "LUNAR_DIPLOMACY",
			"Ardougne Easy Diary"));
		plan.finishedAt.put("Ardougne Easy Diary", 123L);
		plan.finishedAt.put("COOKS_ASSISTANT", 5L);
		plan.finishedAt.put("NOT_A_QUEST", 6L);

		Plan back = store.fromCode(store.toCode(plan));

		assertEquals(java.util.List.of("LUNAR_DIPLOMACY", "Ardougne Easy Diary"), back.sources);
		// Quests and diaries this version knows (also quests done before the plan's own ones)
		assertEquals(Map.of("Ardougne Easy Diary", 123L, "COOKS_ASSISTANT", 5L), back.finishedAt);
		// A plan of an older version has none
		Plan old = DataStore.valid(new com.google.gson.Gson().fromJson("{\"target\":{\"MAGIC\":65},"
			+ "\"method\":{\"MAGIC\":\"ACTIVE\"},\"queue\":[{\"skill\":\"MAGIC\",\"from\":50,\"to\":55,"
			+ "\"method\":\"ACTIVE\"}]}", Plan.class));
		assertTrue(old.sources.isEmpty());
		assertTrue(old.finishedAt.isEmpty());
	}

	@Test
	public void otherTextIsNotAPlan()
	{
		assertNull(store.fromCode("hello"));
		assertNull(store.fromCode("PP1:not base64!"));
		assertNull(store.fromCode(null));
	}

	@Test
	public void aCodeThatUnpacksTooLargeIsRefused() throws Exception
	{
		java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		try (java.util.zip.GZIPOutputStream zip = new java.util.zip.GZIPOutputStream(bytes))
		{
			zip.write(new byte[DataStore.MAX_CODE_BYTES + 10]);
		}
		String code = "PP1:" + java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());

		assertNull(store.fromCode(code));
	}

	@Test
	public void damagedPartsOfAPlanAreLeftOut()
	{
		String json = "{\"target\":{\"MINING\":40,\"NOT_A_SKILL\":50,\"FISHING\":120},"
			+ "\"method\":{\"MINING\":\"AFK\",\"NOT_A_SKILL\":\"AFK\",\"FISHING\":\"AFK\"},"
			+ "\"start\":null,"
			+ "\"queue\":[{\"skill\":\"MINING\",\"from\":10,\"to\":14,\"method\":\"AFK\"},"
			+ "{\"skill\":\"NOPE\",\"from\":1,\"to\":2,\"method\":\"AFK\"},"
			+ "{\"skill\":\"MINING\",\"from\":14,\"to\":18,\"method\":null},"
			+ "{\"skill\":\"MINING\",\"from\":20,\"to\":19,\"method\":\"AFK\"},null]}";

		Plan plan = DataStore.valid(new Gson().fromJson(json, Plan.class));

		assertNotNull(plan);
		assertNotNull(plan.start);
		assertEquals(1, plan.target.size());
		assertEquals(1, plan.method.size());
		assertEquals(1, plan.queue.size());
		assertEquals(14, plan.queue.get(0).to);
	}

	@Test
	public void aPlanWithNothingUsableIsNoPlan()
	{
		String json = "{\"target\":{\"NOT_A_SKILL\":50},\"method\":{\"NOT_A_SKILL\":\"AFK\"},\"queue\":[]}";

		assertNull(DataStore.valid(new Gson().fromJson(json, Plan.class)));
	}

	@Test
	public void startLevelsOutsideOneTo99AreLeftOut()
	{
		// A shared code with start level 0 made the Plan tab fail on every refresh
		String json = "{\"start\":{\"MINING\":0,\"FISHING\":120,\"ATTACK\":40},\"target\":{\"MINING\":50},"
			+ "\"method\":{\"MINING\":\"AFK\"},\"queue\":[]}";

		Plan plan = DataStore.valid(new Gson().fromJson(json, Plan.class));

		assertNotNull(plan);
		assertNull(plan.start.get("MINING"));
		assertNull(plan.start.get("FISHING"));
		assertEquals(40, (int) plan.start.get("ATTACK"));
	}

	@Test
	public void aPlanWithMoreStepsThanPossibleIsRefused()
	{
		StringBuilder steps = new StringBuilder();
		for (int i = 0; i <= DataStore.MAX_STEPS; i++)
		{
			steps.append(i == 0 ? "" : ",").append("{\"skill\":\"MINING\",\"from\":1,\"to\":2,\"method\":\"AFK\"}");
		}
		String json = "{\"target\":{\"MINING\":50},\"method\":{\"MINING\":\"AFK\"},\"queue\":[" + steps + "]}";

		assertNull(DataStore.valid(new Gson().fromJson(json, Plan.class)));
	}

	@Test
	public void aVeryLongTextIsNotUnpacked()
	{
		char[] text = new char[DataStore.MAX_CODE_CHARS + 1];
		java.util.Arrays.fill(text, 'A');

		assertNull(store.fromCode("PP1:" + new String(text)));
	}

	@Test
	public void savedPlanNamesAreShortAndOnOneLine()
	{
		assertEquals("Barrows gloves", DataStore.cleanName("  Barrows\n  gloves "));
		assertEquals(DataStore.MAX_NAME_LENGTH, DataStore.cleanName("x".repeat(500)).length());
		assertEquals("", DataStore.cleanName(null));
	}

	@Test
	public void partOrderKeepsKnownPartsAndAddsMissingOnes()
	{
		assertEquals(GoalsView.PARTS, DataStore.partOrder(null));
		assertEquals(java.util.List.of("upcoming", "plan", "goals", "progress", "reached", "skills"),
			DataStore.partOrder("upcoming,plan,goals,progress,skills"));
		// Unknown and double parts left out, missing ones put right after the part they follow by default
		assertEquals(java.util.List.of("plan", "skills", "upcoming", "goals", "progress", "reached"),
			DataStore.partOrder("skills,nonsense,skills,goals,progress"));
		// A saved order from 1.1.0 (without Recently reached) gets it right after Overview
		assertEquals(java.util.List.of("skills", "progress", "reached", "plan", "goals", "upcoming"),
			DataStore.partOrder("skills,progress,plan,goals,upcoming"));
	}

	@Test
	public void xpGoalsSurviveSavingAndBadOnesAreDropped()
	{
		Plan plan = new Plan();
		plan.target.put("MINING", 80);
		plan.method.put("MINING", Plan.AFK);
		plan.start.put("MINING", 70);
		Plan.Step xp = new Plan.Step("MINING", 70, 71, Plan.AFK);
		xp.fromXp = Experience.getXpForLevel(70);
		xp.toXp = xp.fromXp + 250_000;
		Plan.Step same = new Plan.Step("MINING", 71, 71, Plan.AFK);
		same.fromXp = xp.toXp;
		same.toXp = xp.toXp + 200_000;
		Plan.Step bad = new Plan.Step("MINING", 72, 72, Plan.AFK);
		bad.fromXp = 900_000;
		bad.toXp = 800_000;
		plan.queue.addAll(java.util.List.of(xp, same, bad));
		Plan back = DataStore.valid(new com.google.gson.Gson().fromJson(new com.google.gson.Gson().toJson(plan), Plan.class));
		assertEquals(2, back.queue.size());
		assertEquals(xp.toXp, back.queue.get(0).toXp);
		assertTrue(back.queue.get(1).xpGoal());
	}
}
