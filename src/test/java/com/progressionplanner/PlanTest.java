package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for cutting a plan into small goals. Run them with: ./gradlew test
 */
public class PlanTest
{
	private final Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
	private final Map<Skill, String> methods = new EnumMap<>(Skill.class);

	private void want(Skill skill, int level, int target, String method)
	{
		skillXp.put(skill, Experience.getXpForLevel(level));
		targets.put(skill, target);
		methods.put(skill, method);
	}

	private Plan plan(int maxStep, ProgressionPlannerConfig.Strategy strategy)
	{
		return Plan.of(targets, methods, skillXp, maxStep, strategy, new Random(9), 0);
	}

	@Test
	public void stepsCoverEveryLevelOfEverySkill()
	{
		want(Skill.ATTACK, 40, 65, Plan.ACTIVE);
		want(Skill.HERBLORE, 3, 30, Plan.ACTIVE);
		want(Skill.FISHING, 20, 50, Plan.AFK);
		for (ProgressionPlannerConfig.Strategy strategy : ProgressionPlannerConfig.Strategy.values())
		{
			Plan plan = plan(3, strategy);
			Map<String, Integer> reached = new HashMap<>(plan.start);
			for (Plan.Step step : plan.queue)
			{
				// Each step starts where the last one of its skill ended, and is 1 to 3 levels
				assertEquals(strategy + " " + step.skill, (int) reached.get(step.skill), step.from);
				assertTrue(step.to - step.from >= 1 && step.to - step.from <= 3);
				assertEquals(plan.method.get(step.skill), step.method);
				reached.put(step.skill, step.to);
			}
			assertEquals(plan.target, reached);
		}
	}

	@Test
	public void bigFixedGoalsGoUpTo99AndNoFurther()
	{
		want(Skill.ATTACK, 1, 99, Plan.ACTIVE);
		for (int seed = 0; seed < 50; seed++)
		{
			Plan plan = Plan.of(targets, methods, skillXp, 98, ProgressionPlannerConfig.Strategy.RANDOM,
				new Random(seed), 0);
			int level = 1;
			for (Plan.Step step : plan.queue)
			{
				assertEquals(level, step.from);
				assertTrue(step.to > step.from && step.to <= 99);
				level = step.to;
			}
			assertEquals(99, level);
		}
	}

	@Test
	public void neverTheSameSkillTwiceInARowWhileAnotherIsLeft()
	{
		want(Skill.ATTACK, 40, 60, Plan.ACTIVE);
		want(Skill.THIEVING, 40, 60, Plan.ACTIVE);
		List<Plan.Step> steps = plan(2, ProgressionPlannerConfig.Strategy.RANDOM).upcoming(Plan.ACTIVE);
		for (int i = 1; i < steps.size(); i++)
		{
			boolean otherLeft = false;
			for (int j = i; j < steps.size(); j++)
			{
				otherLeft |= !steps.get(j).skill.equals(steps.get(i - 1).skill);
			}
			if (otherLeft)
			{
				assertNotEquals(steps.get(i - 1).skill, steps.get(i).skill);
			}
		}
	}

	@Test
	public void lowestFirstTrainsTheLowestSkill()
	{
		want(Skill.ATTACK, 40, 50, Plan.ACTIVE);
		want(Skill.THIEVING, 10, 50, Plan.ACTIVE);
		Plan plan = plan(1, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL);
		assertEquals("THIEVING", plan.queue.get(0).skill);
		assertEquals("THIEVING", plan.queue.get(2).skill);
	}

	@Test
	public void skillsAlreadyThereAreLeftOut()
	{
		want(Skill.ATTACK, 40, 30, Plan.ACTIVE);
		assertNull(plan(2, ProgressionPlannerConfig.Strategy.RANDOM));
		want(Skill.MINING, 10, 12, Plan.AFK);
		Plan plan = plan(2, ProgressionPlannerConfig.Strategy.RANDOM);
		assertEquals(1, plan.target.size());
		assertTrue(plan.upcoming(Plan.ACTIVE).isEmpty());
	}

	@Test
	public void takeDropsStepsYouAlreadyReached()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		Plan plan = plan(1, ProgressionPlannerConfig.Strategy.RANDOM);
		skillXp.put(Skill.ATTACK, Experience.getXpForLevel(45));
		Plan.Step step = plan.take(Plan.ACTIVE, skillXp);
		assertEquals(46, step.to);
		assertNull(plan.take(Plan.ACTIVE, skillXp));
		assertNull(plan.take(Plan.AFK, skillXp));
	}

	@Test
	public void goalNameIsTheSkillAndLevels()
	{
		Goal goal = new Goal();
		goal.type = Goal.Type.SKILL;
		goal.skill = Skill.THIEVING;
		goal.startXp = 0;
		goal.targetXp = Experience.getXpForLevel(2);
		assertEquals(Skill.THIEVING.getName() + " 1 -> 2", goal.describe());
	}

	@Test
	public void moveOnlyWithinOneMethod()
	{
		want(Skill.ATTACK, 20, 21, Plan.ACTIVE);
		want(Skill.FISHING, 30, 31, Plan.AFK);
		want(Skill.THIEVING, 40, 41, Plan.ACTIVE);
		Plan plan = plan(2, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL);
		// Queue: Attack, Thieving (active), Fishing (AFK)
		assertEquals("ATTACK", plan.queue.get(0).skill);
		plan.move(0, 1);
		assertEquals("THIEVING", plan.queue.get(0).skill);
		assertEquals("ATTACK", plan.queue.get(1).skill);
		plan.move(1, 2);
		assertEquals("FISHING", plan.queue.get(2).skill);
	}

	@Test
	public void movingKeepsEachSkillInLevelOrder()
	{
		want(Skill.ATTACK, 20, 22, Plan.ACTIVE);
		want(Skill.THIEVING, 40, 42, Plan.ACTIVE);
		Plan plan = plan(1, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL);
		// Queue: Attack 20-21, Thieving 40-41, Attack 21-22, Thieving 41-42; drag the first Attack to the end
		plan.move(0, 3);
		int lastFrom = 0;
		for (Plan.Step step : plan.queue)
		{
			if (step.skill.equals("ATTACK"))
			{
				assertTrue(step.from > lastFrom);
				lastFrom = step.from;
			}
		}
		assertEquals("THIEVING", plan.queue.get(0).skill);
	}

	@Test
	public void smartGoalsAreBigAtLowLevelsAndSmallAtHighLevels()
	{
		assertEquals("[15, 29]", Arrays.toString(Plan.smartRange(1)));
		assertEquals("[4, 7]", Arrays.toString(Plan.smartRange(50)));
		assertEquals("[1, 3]", Arrays.toString(Plan.smartRange(84)));
		assertEquals("[1, 2]", Arrays.toString(Plan.smartRange(95)));
		want(Skill.FISHING, 1, 99, Plan.AFK);
		for (Plan.Step step : plan(0, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL).queue)
		{
			int[] range = Plan.smartRange(step.from);
			assertTrue(step.to == 99 || step.to - step.from >= range[0]);
			assertTrue(step.to - step.from <= range[1]);
		}
	}

	private Map<Skill, Integer> levels()
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Integer> entry : skillXp.entrySet())
		{
			levels.put(entry.getKey(), Experience.getLevelForXp(entry.getValue()));
		}
		return levels;
	}

	@Test
	public void checkpointFocusTrainsTheFirstCheckpointFirstAndStopsAtItsLevel()
	{
		want(Skill.RANGED, 15, 60, Plan.ACTIVE);
		want(Skill.AGILITY, 40, 56, Plan.ACTIVE);
		want(Skill.HERBLORE, 30, 50, Plan.ACTIVE);
		Plan plan = plan(0, ProgressionPlannerConfig.Strategy.RANDOM);
		Map<Skill, Integer> pass = new EnumMap<>(Skill.class);
		pass.put(Skill.RANGED, 25);
		Map<Skill, Integer> regicide = new EnumMap<>(Skill.class);
		regicide.put(Skill.AGILITY, 56);
		List<Plan.Focus> focus = Arrays.asList(new Plan.Focus("UNDERGROUND_PASS", pass),
			new Plan.Focus("REGICIDE", regicide));
		// Always toward the checkpoint: Ranged up to exactly 25 first, then Agility for Regicide
		plan.refocus(focus, 1.0, "STRONG", levels(), 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(2));
		assertEquals("STRONG", plan.focus);
		Plan.Step first = plan.queue.get(0);
		assertEquals("RANGED", first.skill);
		assertEquals("UNDERGROUND_PASS", first.checkpoint);
		assertTrue(first.to <= 25);
		boolean rangedAt25 = false;
		for (Plan.Step step : plan.queue)
		{
			if ("RANGED".equals(step.skill) && step.from < 25)
			{
				assertTrue(step.to <= 25);
			}
			rangedAt25 |= "RANGED".equals(step.skill) && step.to == 25;
		}
		assertTrue(rangedAt25);
		// Every level is still in the plan, each skill in order
		Map<String, Integer> reached = new HashMap<>(plan.start);
		for (Plan.Step step : plan.queue)
		{
			assertEquals(step.skill, (int) reached.get(step.skill), step.from);
			reached.put(step.skill, step.to);
		}
		assertEquals(plan.target, reached);
	}

	@Test
	public void checkpointFocusKeepsOtherSkillsInBetween()
	{
		want(Skill.RANGED, 1, 60, Plan.ACTIVE);
		want(Skill.HERBLORE, 1, 60, Plan.ACTIVE);
		want(Skill.MINING, 1, 60, Plan.ACTIVE);
		Plan plan = plan(1, ProgressionPlannerConfig.Strategy.RANDOM);
		Map<Skill, Integer> needs = new EnumMap<>(Skill.class);
		needs.put(Skill.RANGED, 60);
		plan.refocus(List.of(new Plan.Focus("X", needs)), 0.6, "LIGHT", levels(), 1,
			ProgressionPlannerConfig.Strategy.RANDOM, new Random(7));
		int ranged = 0;
		int others = 0;
		for (int i = 0; i < 40; i++)
		{
			if ("RANGED".equals(plan.queue.get(i).skill))
			{
				ranged++;
			}
			else
			{
				others++;
			}
		}
		// More Ranged than either other skill, but never only Ranged
		assertTrue(ranged > others / 2);
		assertTrue(others >= 10);
	}

	@Test
	public void checkpointFocusOffGivesThePlainOrderAgain()
	{
		want(Skill.RANGED, 15, 40, Plan.ACTIVE);
		want(Skill.FISHING, 20, 40, Plan.AFK);
		Plan plan = plan(2, ProgressionPlannerConfig.Strategy.RANDOM);
		plan.refocus(List.of(), 0, "OFF", levels(), 2, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1));
		assertEquals("OFF", plan.focus);
		Map<String, Integer> reached = new HashMap<>(plan.start);
		for (Plan.Step step : plan.queue)
		{
			assertNull(step.checkpoint);
			assertEquals(plan.method.get(step.skill), step.method);
			assertEquals(step.skill, (int) reached.get(step.skill), step.from);
			reached.put(step.skill, step.to);
		}
		assertEquals(plan.target, reached);
	}

	private Plan plan(ProgressionPlannerConfig.GoalType type, int seed)
	{
		return Plan.of(targets, methods, skillXp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(seed), 0,
			new Plan.Kind(type, 70));
	}

	/**
	 * Every XP from each skill's start to its level wanted is in the queue once, in order (XP goals end where the
	 * next goal of the skill starts; a goal of whole levels starts at the start of its level).
	 */
	private void assertXpChain(Plan plan)
	{
		Map<String, Integer> at = new HashMap<>();
		plan.start.forEach((skill, level) -> at.put(skill, Experience.getXpForLevel(level)));
		for (Plan.Step step : plan.queue)
		{
			int start = step.xpGoal() ? step.fromXp : Experience.getXpForLevel(step.from);
			assertTrue(step.skill + " starts where the last goal ended",
				step.xpGoal() ? start == at.get(step.skill) : Experience.getLevelForXp(at.get(step.skill)) == step.from);
			assertTrue(step.targetXp() > at.get(step.skill));
			at.put(step.skill, step.targetXp());
		}
		plan.target.forEach((skill, level) -> assertEquals(skill, Experience.getXpForLevel(level), (int) at.get(skill)));
	}

	@Test
	public void xpGoalsGetBiggerAtHigherLevels()
	{
		int[][] expected = {{10, 20_000}, {50, 100_000}, {80, 300_000}, {95, 400_000}};
		for (int[] row : expected)
		{
			for (int seed = 0; seed < 20; seed++)
			{
				int size = Plan.xpGoalSize(row[0], 0, new Random(seed));
				assertTrue(row[0] + ": " + size, size >= row[1] * 0.79 && size <= row[1] * 1.21);
				assertEquals(0, size % (size < 10_000 ? 1_000 : size < 100_000 ? 5_000 : 10_000));
			}
		}
		// Fixed: the XP of 1 up to that many levels from here
		int fixed = Plan.xpGoalSize(60, 1, new Random(1));
		int oneLevel = Experience.getXpForLevel(61) - Experience.getXpForLevel(60);
		assertTrue(Math.abs(fixed - oneLevel) <= 5_000);
	}

	@Test
	public void xpGoalsCoverEveryLevelAndEndAtTheLevelWanted()
	{
		want(Skill.MINING, 60, 85, Plan.AFK);
		want(Skill.AGILITY, 20, 50, Plan.ACTIVE);
		Plan plan = plan(ProgressionPlannerConfig.GoalType.XP, 4);
		for (Plan.Step step : plan.queue)
		{
			assertTrue(step.xpGoal());
			assertTrue(step.amount().startsWith("+") && step.amount().endsWith(" XP"));
		}
		assertXpChain(plan);
	}

	@Test
	public void xpGoalsFromALevelOn()
	{
		want(Skill.FISHING, 40, 90, Plan.ACTIVE);
		Plan plan = plan(ProgressionPlannerConfig.GoalType.FROM_LEVEL, 2);
		boolean levels = false;
		boolean xp = false;
		for (Plan.Step step : plan.queue)
		{
			assertEquals(step.from >= 70, step.xpGoal());
			levels |= !step.xpGoal();
			xp |= step.xpGoal();
		}
		assertTrue(levels && xp);
		assertXpChain(plan);
	}

	@Test
	public void mixedGoalsHaveBoth()
	{
		want(Skill.COOKING, 30, 95, Plan.ACTIVE);
		want(Skill.WOODCUTTING, 30, 95, Plan.AFK);
		Plan plan = plan(ProgressionPlannerConfig.GoalType.MIXED, 5);
		boolean levels = false;
		boolean xp = false;
		for (Plan.Step step : plan.queue)
		{
			levels |= !step.xpGoal();
			xp |= step.xpGoal();
		}
		assertTrue(levels && xp);
		assertXpChain(plan);
		// Only levels: as before, no XP goal
		for (Plan.Step step : plan(ProgressionPlannerConfig.GoalType.LEVELS, 5).queue)
		{
			assertTrue(!step.xpGoal());
		}
	}

	@Test
	public void xpGoalsStopAtACheckpointLevel()
	{
		want(Skill.RANGED, 20, 60, Plan.ACTIVE);
		want(Skill.HERBLORE, 20, 30, Plan.ACTIVE);
		Plan plan = plan(ProgressionPlannerConfig.GoalType.XP, 3);
		Map<Skill, Integer> pass = new EnumMap<>(Skill.class);
		pass.put(Skill.RANGED, 25);
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		skillXp.forEach((skill, xp) -> levels.put(skill, Experience.getLevelForXp(xp)));
		plan.refocus(List.of(new Plan.Focus("UNDERGROUND_PASS", pass)), 1.0, "STRONG", levels, skillXp, 0,
			ProgressionPlannerConfig.Strategy.RANDOM, new Random(3), new Plan.Kind(ProgressionPlannerConfig.GoalType.XP, 70));
		boolean at25 = false;
		for (Plan.Step step : plan.queue)
		{
			if ("RANGED".equals(step.skill) && step.fromXp < Experience.getXpForLevel(25))
			{
				assertTrue(step.toXp <= Experience.getXpForLevel(25));
				at25 |= step.toXp == Experience.getXpForLevel(25);
			}
		}
		assertTrue(at25);
		assertXpChain(plan);
	}
}
