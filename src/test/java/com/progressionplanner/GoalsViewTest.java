package com.progressionplanner;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Tests for how the Plan tab and the goal cards write a time.
 */
public class GoalsViewTest
{
	@Test
	public void durationIsRoundedToDaysHoursOrFiveMinutes()
	{
		assertEquals("5 min", GoalsView.duration(0.01));
		assertEquals("45 min", GoalsView.duration(0.75));
		assertEquals("35 min", GoalsView.duration(34 / 60.0));
		// 58 minutes rounds to the hour
		assertEquals("1 hour", GoalsView.duration(58 / 60.0));
		assertEquals("3 hours", GoalsView.duration(3 + 1 / 3.0));
		assertEquals("17 hours", GoalsView.duration(17));
		// 23 hours 40 minutes is about a day
		assertEquals("1 day", GoalsView.duration(23 + 2 / 3.0));
		assertEquals("1 day", GoalsView.duration(24));
		assertEquals("3 days", GoalsView.duration(76));
		assertEquals("7 days", GoalsView.duration(6 * 24 + 19));
		assertEquals("415 days", GoalsView.duration(9962));
	}

	@Test
	public void roundedTimeLeftIsWholeDaysOrHours()
	{
		assertEquals("< 1 hour", GoalCard.roundedTime(0.99));
		assertEquals("1 hour", GoalCard.roundedTime(1));
		assertEquals("5 hours", GoalCard.roundedTime(5 + 22 / 60.0));
		assertEquals("23 hours", GoalCard.roundedTime(23.9));
		assertEquals("1 day", GoalCard.roundedTime(30));
		assertEquals("6 days", GoalCard.roundedTime(6 * 24 + 19));
	}

	@Test
	public void exactTimeLeftIsLikeTheXpTracker()
	{
		assertEquals("5 hours 22:12", GoalCard.timeLeft(5 + 22 / 60.0 + 12 / 3600.0));
		assertEquals("43:49", GoalCard.timeLeft(43 / 60.0 + 49 / 3600.0));
	}

	@Test
	public void rightColumnMovesLeftOnlyWhenItDoesNotFit()
	{
		// Room enough: the right column starts halfway
		assertEquals(87, GoalCard.Columns.split(170, 60, 50, 70, 60));
		// "Actions left: 32.0k" is too wide for half: it moves left, the left column still fits
		assertEquals(170 - 100, GoalCard.Columns.split(170, 55, 45, 100, 80));
		// Not side by side: the right column uses its short caption
		assertEquals(170 - 90, GoalCard.Columns.split(170, 75, 60, 120, 90));
		// Very narrow: the left keeps its short text, the right gets the rest
		assertEquals(54, GoalCard.Columns.split(120, 65, 50, 105, 80));
	}

	@Test
	public void planProgressInLevelsOrXp()
	{
		java.util.Map<net.runelite.api.Skill, Integer> xp = new java.util.EnumMap<>(net.runelite.api.Skill.class);
		java.util.Map<net.runelite.api.Skill, Integer> targets = new java.util.EnumMap<>(net.runelite.api.Skill.class);
		java.util.Map<net.runelite.api.Skill, String> methods = new java.util.EnumMap<>(net.runelite.api.Skill.class);
		xp.put(net.runelite.api.Skill.MINING, net.runelite.api.Experience.getXpForLevel(10));
		targets.put(net.runelite.api.Skill.MINING, 90);
		methods.put(net.runelite.api.Skill.MINING, Plan.AFK);
		PanelData data = new PanelData();
		data.plan = Plan.of(targets, methods, xp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new java.util.Random(1), 0);
		// Halfway in levels (50 of 80), but far from halfway in XP
		data.skillXp.put(net.runelite.api.Skill.MINING, net.runelite.api.Experience.getXpForLevel(50));
		data.progressInLevels = true;
		GoalsView.Estimate levels = GoalsView.Estimate.of(data);
		assertEquals(50, levels.percent);
		assertEquals("40 of 80 levels", levels.amountText());
		data.progressInLevels = false;
		GoalsView.Estimate inXp = GoalsView.Estimate.of(data);
		assertEquals(1, inXp.percent);
		assertEquals(inXp.xpTotal, net.runelite.api.Experience.getXpForLevel(90) - net.runelite.api.Experience.getXpForLevel(10));
	}

	@Test
	public void theBarTellsMoreOnHover()
	{
		Goal goal = new Goal();
		goal.startXp = net.runelite.api.Experience.getXpForLevel(66);
		goal.targetXp = net.runelite.api.Experience.getXpForLevel(68);
		goal.currentXp = goal.startXp + 1000;
		String tip = GoalCard.barTooltip(goal);
		assertEquals(true, tip.contains("2 levels"));
		assertEquals(true, tip.contains("at level 66"));
		assertEquals(true, tip.contains(" XP left"));
	}
}
