package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for the goal engine (plan goals, progress, replace, saving), without RuneLite running.
 * Run them with: ./gradlew test
 */
public class GoalEngineTest
{
	/**
	 * Keeps saved data in memory instead of in RuneLite's config.
	 */
	static final class MemoryStore extends DataStore
	{
		List<Goal> saved = new ArrayList<>();
		Plan plan;

		MemoryStore()
		{
			super(null, null, "test");
		}

		@Override
		Plan loadPlan()
		{
			return plan;
		}

		@Override
		void savePlan(Plan plan)
		{
			this.plan = plan;
		}

		@Override
		List<Goal> loadGoals()
		{
			return new ArrayList<>(saved);
		}

		int goalSaves;
		List<PlanRecord> history = new ArrayList<>();

		@Override
		List<PlanRecord> loadHistory()
		{
			return new ArrayList<>(history);
		}

		@Override
		void saveHistory(List<PlanRecord> history)
		{
			this.history = new ArrayList<>(history);
		}

		@Override
		void saveGoals(List<Goal> goals)
		{
			saved = new ArrayList<>(goals);
			goalSaves++;
		}
	}

	private final Map<Skill, Integer> skillXp = new ConcurrentHashMap<>();
	// What the engine reported as reached: goal ids, and "PLAN" for the whole plan
	private final List<String> reached = new ArrayList<>();
	private final MemoryStore store = new MemoryStore();
	private final Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
	private final Map<Skill, String> methods = new EnumMap<>(Skill.class);

	private GoalEngine engine()
	{
		GoalEngine engine = new GoalEngine(store, skillXp);
		engine.setOnReached(goal -> reached.add(goal == null ? "PLAN" : goal.id));
		engine.load();
		return engine;
	}

	/**
	 * Sets a skill's level and adds it to the plan with a target and method.
	 */
	private void want(Skill skill, int level, int target, String method)
	{
		skillXp.put(skill, xp(level));
		targets.put(skill, target);
		methods.put(skill, method);
	}

	private Plan plan(int maxStep)
	{
		return Plan.of(targets, methods, skillXp, maxStep, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL, new Random(5), 0);
	}

	private void reach(GoalEngine engine, Goal goal)
	{
		skillXp.put(goal.skill, goal.targetXp);
		engine.onXp(goal.skill, goal.targetXp);
	}

	private static int xp(int level)
	{
		return Experience.getXpForLevel(level);
	}

	private static Goal find(List<Goal> goals, String id)
	{
		for (Goal goal : goals)
		{
			if (goal.id.equals(id))
			{
				return goal;
			}
		}
		return null;
	}

	private static Goal find(GoalEngine engine, String id)
	{
		for (Goal goal : engine.active())
		{
			if (goal.id.equals(id))
			{
				return goal;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ plan goals

	@Test
	public void noGoalsWithoutAPlan()
	{
		skillXp.put(Skill.MINING, xp(10));
		Goal old = new Goal();
		old.type = Goal.Type.SKILL;
		old.skill = Skill.MINING;
		old.status = Goal.Status.CURRENT;
		old.targetXp = xp(20);
		store.saved.add(old);
		GoalEngine engine = engine();
		engine.syncAll();
		assertTrue(engine.active().isEmpty());
	}

	@Test
	public void renamePlanIsSavedAndCleaned()
	{
		want(Skill.ATTACK, 40, 45, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		assertEquals("Custom plan", engine.plan().displayName());

		engine.renamePlan("  Barrows   gloves ");
		assertEquals("Barrows gloves", store.plan.name);
		assertEquals("Barrows gloves", engine.plan().displayName());

		engine.renamePlan("");
		assertNull(store.plan.name);
	}

	@Test
	public void xpBeforeSyncDoesNotTouchGoals()
	{
		want(Skill.ATTACK, 40, 45, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal goal = engine.active(Plan.ACTIVE);
		int before = goal.currentXp;

		// Logged out: XP of the next account arrives before its goals are loaded and synced
		engine.setSynced(false);
		engine.onXp(Skill.ATTACK, xp(99));
		assertEquals(before, find(engine, goal.id).currentXp);
		assertEquals(Goal.Status.CURRENT, find(engine, goal.id).status);
	}

	@Test
	public void oneActiveAndOneAfkGoal()
	{
		want(Skill.ATTACK, 40, 45, Plan.ACTIVE);
		want(Skill.THIEVING, 20, 25, Plan.ACTIVE);
		want(Skill.FISHING, 30, 33, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));

		assertEquals(2, engine.active().size());
		Goal active = engine.active(Plan.ACTIVE);
		Goal afk = engine.active(Plan.AFK);
		assertTrue(active.skill == Skill.ATTACK || active.skill == Skill.THIEVING);
		assertEquals(Skill.FISHING, afk.skill);
	}

	@Test
	public void reachingAGoalStartsTheNextOfItsMethod()
	{
		want(Skill.ATTACK, 40, 44, Plan.ACTIVE);
		want(Skill.FISHING, 30, 33, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal first = engine.active(Plan.ACTIVE);
		Goal afk = engine.active(Plan.AFK);

		reach(engine, first);

		assertEquals(Goal.Status.COMPLETED, first.status);
		Goal next = engine.active(Plan.ACTIVE);
		assertNotNull(next);
		assertNotEquals(first.id, next.id);
		assertEquals(Skill.ATTACK, next.skill);
		// The AFK goal is untouched
		assertEquals(afk.id, engine.active(Plan.AFK).id);
		assertTrue(reached.contains(first.id));
	}

	@Test
	public void switchingASkillMovesItsGoalsToTheOtherList()
	{
		want(Skill.ATTACK, 40, 44, Plan.ACTIVE);
		want(Skill.THIEVING, 20, 25, Plan.ACTIVE);
		want(Skill.FISHING, 30, 36, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal active = engine.active(Plan.ACTIVE);
		assertEquals(Skill.FISHING, engine.active(Plan.AFK).skill);

		engine.switchMethod(Skill.FISHING, Plan.ACTIVE);

		// The Active goal stays; Fishing is next in the Active list, and no AFK skill is left
		assertEquals(active.id, engine.active(Plan.ACTIVE).id);
		assertNull(engine.active(Plan.AFK));
		Plan plan = engine.plan();
		assertEquals(Plan.ACTIVE, plan.method.get("FISHING"));
		assertEquals("FISHING", plan.queue.get(0).skill);
		for (Plan.Step step : plan.queue)
		{
			assertEquals(Plan.ACTIVE, step.method);
		}
		// Every Fishing level is still in the plan: from 30 to 36
		int from = 36;
		int to = 0;
		for (Plan.Step step : plan.queue)
		{
			if ("FISHING".equals(step.skill))
			{
				from = Math.min(from, step.from);
				to = Math.max(to, step.to);
			}
		}
		assertEquals(30, from);
		assertEquals(36, to);
		// Saved
		assertEquals(Plan.ACTIVE, store.plan.method.get("FISHING"));
	}

	@Test
	public void switchingIntoAnEmptyListStartsTheGoalAtOnce()
	{
		want(Skill.ATTACK, 40, 44, Plan.ACTIVE);
		want(Skill.FISHING, 30, 31, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(1));
		reach(engine, engine.active(Plan.AFK));
		assertNull(engine.active(Plan.AFK));

		engine.switchMethod(Skill.ATTACK, Plan.AFK);

		Goal afk = engine.active(Plan.AFK);
		assertNotNull(afk);
		assertEquals(Skill.ATTACK, afk.skill);
		assertEquals(Plan.AFK, afk.method);
		assertNull(engine.active(Plan.ACTIVE));
		assertFalse(engine.plan().complete());
	}

	@Test
	public void switchingToTheSameMethodOrAnUnknownSkillDoesNothing()
	{
		want(Skill.ATTACK, 40, 44, Plan.ACTIVE);
		want(Skill.FISHING, 30, 33, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		String active = engine.active(Plan.ACTIVE).id;
		String afk = engine.active(Plan.AFK).id;

		engine.switchMethod(Skill.ATTACK, Plan.ACTIVE);
		engine.switchMethod(Skill.MINING, Plan.AFK);
		engine.switchMethod(Skill.ATTACK, "SOMETHING");

		assertEquals(active, engine.active(Plan.ACTIVE).id);
		assertEquals(afk, engine.active(Plan.AFK).id);
		assertEquals(Plan.ACTIVE, engine.plan().method.get("ATTACK"));
	}

	@Test
	public void aReplacedPlanGoesToTheHistoryWithWhatWasReached() throws Exception
	{
		want(Skill.ATTACK, 40, 50, Plan.ACTIVE);
		want(Skill.FISHING, 30, 40, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		Plan first = plan(2);
		first.createdAt = System.currentTimeMillis() - 1000;
		first.name = "First";
		engine.setPlan(first);
		Goal goal = engine.active(Plan.ACTIVE);
		int levels = Experience.getLevelForXp(goal.targetXp) - Experience.getLevelForXp(goal.startXp);
		reach(engine, goal);

		Plan second = plan(2);
		second.createdAt = System.currentTimeMillis();
		engine.setPlan(second);

		assertEquals(1, store.history.size());
		PlanRecord record = store.history.get(0);
		assertEquals("First", record.name);
		assertEquals(PlanRecord.REPLACED, record.outcome);
		assertEquals(1, record.goals);
		assertEquals(levels, record.levels);
		assertTrue(record.contains(goal.completedAt));

		// A plan in which nothing was reached leaves no trace
		engine.setPlan(null);
		assertEquals(1, store.history.size());

		// Deleting it from the history takes its goals along
		engine.removeFromHistory(record.startedAt, record.endedAt);
		assertTrue(store.history.isEmpty());
		assertNull(find(store.saved, goal.id));
	}

	@Test
	public void aCompletedPlanIsKeptAsCompleted()
	{
		want(Skill.ATTACK, 40, 41, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		Plan plan = plan(1);
		plan.createdAt = System.currentTimeMillis() - 1000;
		engine.setPlan(plan);
		reach(engine, engine.active(Plan.ACTIVE));
		assertTrue(engine.plan().complete());

		engine.setPlan(null);

		assertEquals(PlanRecord.COMPLETED, store.history.get(0).outcome);
		engine.clearHistory();
		assertTrue(store.history.isEmpty());
	}

	@Test
	public void aMethodWithoutGoalsLeftShowsNoGoal()
	{
		want(Skill.ATTACK, 40, 41, Plan.ACTIVE);
		want(Skill.FISHING, 30, 40, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(1));

		reach(engine, engine.active(Plan.ACTIVE));

		assertNull(engine.active(Plan.ACTIVE));
		assertNotNull(engine.active(Plan.AFK));
		assertEquals(1, engine.active().size());
	}

	@Test
	public void planIsCompleteWhenEveryGoalIsReached()
	{
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		want(Skill.FISHING, 30, 31, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(1));

		for (int i = 0; i < 10 && !engine.active().isEmpty(); i++)
		{
			reach(engine, engine.active().get(0));
		}

		assertTrue(engine.plan().complete());
		assertTrue(engine.active().isEmpty());
		assertTrue(reached.contains("PLAN"));
		PanelData data = new PanelData();
		engine.fill(data);
		assertTrue(data.planComplete);
		assertTrue(data.upcoming.isEmpty());
	}

	@Test
	public void upcomingGoalsAreTheRestOfTheQueue()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		want(Skill.FISHING, 30, 32, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		Plan plan = plan(2);
		int attackSteps = plan.upcoming(Plan.ACTIVE).size();
		engine.setPlan(plan);
		PanelData data = new PanelData();
		engine.fill(data);
		// The first Attack step and the first Fishing step are open; the rest is upcoming
		int fishingSteps = data.upcoming.size() - (attackSteps - 1);
		assertTrue(fishingSteps >= 0);
		assertEquals(attackSteps - 1, data.upcoming.stream().filter(s -> s.method.equals(Plan.ACTIVE)).count());
		assertEquals(46, data.upcoming.stream().filter(s -> s.method.equals(Plan.ACTIVE))
			.mapToInt(s -> s.to).max().getAsInt());
	}

	@Test
	public void levelsGainedElsewhereSkipReachedSteps()
	{
		want(Skill.ATTACK, 40, 50, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(1));
		Goal first = engine.active(Plan.ACTIVE);

		// Straight to 45: the steps up to 45 are done
		skillXp.put(Skill.ATTACK, xp(45));
		engine.onXp(Skill.ATTACK, xp(45));

		assertEquals(Goal.Status.COMPLETED, first.status);
		Goal next = engine.active(Plan.ACTIVE);
		assertEquals(46, Experience.getLevelForXp(next.targetXp));
	}

	@Test
	public void newPlanReplacesTheOpenGoals()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal old = engine.active(Plan.ACTIVE);

		targets.clear();
		methods.clear();
		want(Skill.MINING, 10, 12, Plan.AFK);
		engine.setPlan(plan(2));

		assertNull(find(engine, old.id));
		assertNull(engine.active(Plan.ACTIVE));
		assertEquals(Skill.MINING, engine.active(Plan.AFK).skill);
	}

	@Test
	public void clearPlanKeepsTheCompletedGoals()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal reached = engine.active(Plan.ACTIVE);
		reach(engine, reached);

		engine.setPlan(null);

		assertNull(engine.plan());
		assertTrue(engine.active().isEmpty());
		assertTrue(store.saved.stream().anyMatch(goal -> goal.id.equals(reached.id)
			&& goal.status == Goal.Status.COMPLETED));
	}

	@Test
	public void goalsOfOlderVersionsAreRemoved()
	{
		// A goal type of an older version (e.g. a boss goal) is read as null
		Goal boss = new Goal();
		boss.type = null;
		boss.status = Goal.Status.CURRENT;
		store.saved.add(boss);
		Goal noMethod = new Goal();
		noMethod.type = Goal.Type.SKILL;
		noMethod.skill = Skill.MINING;
		noMethod.status = Goal.Status.CURRENT;
		noMethod.targetXp = xp(20);
		store.saved.add(noMethod);
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		store.plan = plan(2);

		GoalEngine engine = engine();
		engine.syncAll();

		assertNull(find(engine, boss.id));
		assertNull(find(engine, noMethod.id));
		assertEquals(Skill.ATTACK, engine.active(Plan.ACTIVE).skill);
	}

	// ------------------------------------------------------------------ replace

	@Test
	public void replaceSwapsTheGoalWithAnUpcomingGoal()
	{
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		want(Skill.THIEVING, 20, 22, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(Plan.of(targets, methods, skillXp, 2, ProgressionPlannerConfig.Strategy.LOWEST_LEVEL,
			new Random(5), 0));
		Goal old = engine.active(Plan.ACTIVE);
		PanelData data = new PanelData();
		engine.fill(data);
		Plan.Step other = data.upcoming.stream().filter(step -> !step.skill.equals(old.skill.name())).findFirst().get();

		engine.replaceWith(old.id, other);

		Goal now = engine.active(Plan.ACTIVE);
		assertEquals(other.skill, now.skill.name());
		assertEquals(other.to, Experience.getLevelForXp(now.targetXp));
		PanelData after = new PanelData();
		engine.fill(after);
		// The old goal took the place of the chosen one
		assertEquals(old.skill.name(), after.upcoming.get(other.position).skill);
	}

	@Test
	public void thePanelsPlanCopyKeepsWhatIsLeftOfTheOpenGoals()
	{
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(5));
		// The only step is now the open goal, so the plan's own queue is empty
		assertTrue(engine.plan().queue.isEmpty());

		PanelData data = new PanelData();
		engine.fill(data);

		assertEquals(1, data.plan.queue.size());
		Plan.Step left = data.plan.queue.get(0);
		assertEquals("ATTACK", left.skill);
		assertEquals(40, left.from);
		assertEquals(42, left.to);
		// A copy: changing it leaves the engine's plan alone
		data.plan.queue.clear();
		data.goals.get(0).currentXp = 0;
		assertTrue(engine.plan().queue.isEmpty());
		assertEquals(xp(40), engine.active(Plan.ACTIVE).currentXp);
	}

	@Test
	public void xpAloneIsOnlySavedWhenFlushed()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(5));
		Goal goal = engine.active(Plan.ACTIVE);
		int gained = goal.startXp + 10;

		int saves = store.goalSaves;

		engine.onXp(Skill.ATTACK, gained);
		engine.saveIfDirty();
		assertEquals(saves, store.goalSaves);

		engine.flush();
		assertEquals(saves + 1, store.goalSaves);
		assertEquals(gained, find(store.saved, goal.id).currentXp);
	}

	@Test
	public void aReplacingGoalThatIsAlreadyReachedCompletesAtOnce()
	{
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		want(Skill.STRENGTH, 40, 42, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(5));
		Goal open = engine.active(Plan.ACTIVE);
		PanelData data = new PanelData();
		engine.fill(data);
		Plan.Step other = data.upcoming.get(0);
		// The other skill reached its level in the meantime, without an XP drop the engine saw
		skillXp.put(other.skill(), xp(other.to));

		engine.replaceWith(open.id, other);

		assertEquals(open.skill, engine.active(Plan.ACTIVE).skill);
	}

	@Test
	public void savedDataKeysAreNotSettings()
	{
		assertTrue(DataStore.isDataKey("goals"));
		assertTrue(DataStore.isDataKey("rateMemory"));
		assertFalse(DataStore.isDataKey("pauseMinutes"));
	}

	@Test
	public void goalsWithImpossibleXpAreDroppedWhenLoaded()
	{
		Goal negative = new Goal();
		negative.skill = Skill.MINING;
		negative.status = Goal.Status.COMPLETED;
		negative.startXp = -5;
		negative.targetXp = 100;
		Goal tooMuch = new Goal();
		tooMuch.skill = Skill.MINING;
		tooMuch.status = Goal.Status.COMPLETED;
		tooMuch.targetXp = GoalEngine.MAX_XP + 1;
		Goal fine = new Goal();
		fine.skill = Skill.MINING;
		fine.status = Goal.Status.COMPLETED;
		fine.targetXp = 83;
		store.saved.add(negative);
		store.saved.add(tooMuch);
		store.saved.add(fine);

		GoalEngine engine = engine();
		PanelData data = new PanelData();
		engine.fill(data);

		assertNull(find(data.goals, negative.id));
		assertNull(find(data.goals, tooMuch.id));
		assertNotNull(find(data.goals, fine.id));
	}

	@Test
	public void replaceWithAGoalThatIsNoLongerUpcomingDoesNothing()
	{
		want(Skill.ATTACK, 40, 42, Plan.ACTIVE);
		want(Skill.STRENGTH, 40, 42, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(5));
		Goal open = engine.active(Plan.ACTIVE);
		// A goal the panel showed earlier, which is not in the queue any more
		Plan.Step gone = new Plan.Step("RANGED", 10, 12, Plan.ACTIVE);

		engine.replaceWith(open.id, gone);

		assertEquals(open.id, engine.active(Plan.ACTIVE).id);
	}

	@Test
	public void goalsAreSavedAndLoadedAgain()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		String id = engine.active(Plan.ACTIVE).id;
		int left = store.plan.queue.size();

		GoalEngine reloaded = engine();
		reloaded.syncAll();
		assertEquals(id, reloaded.active(Plan.ACTIVE).id);
		assertEquals(left, store.plan.queue.size());
	}

	@Test
	public void refocusKeepsTheOpenGoalAndStartsWhereItEnds()
	{
		want(Skill.RANGED, 15, 40, Plan.ACTIVE);
		want(Skill.AGILITY, 40, 56, Plan.ACTIVE);
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(plan(3));
		Goal open = engine.active(Plan.ACTIVE);
		int openTo = Experience.getLevelForXp(open.targetXp);
		Map<Skill, Integer> needs = new EnumMap<>(Skill.class);
		needs.put(Skill.RANGED, 25);
		engine.refocus(List.of(new Plan.Focus("UNDERGROUND_PASS", needs)), 1.0, "STRONG", 3,
			ProgressionPlannerConfig.Strategy.RANDOM, new Random(3));
		assertEquals(open.id, engine.active(Plan.ACTIVE).id);
		Map<String, Integer> reachedLevel = new java.util.HashMap<>();
		reachedLevel.put("RANGED", 15);
		reachedLevel.put("AGILITY", 40);
		reachedLevel.put(open.skill.name(), openTo);
		for (Plan.Step step : engine.plan().queue)
		{
			assertEquals(step.skill, (int) reachedLevel.get(step.skill), step.from);
			reachedLevel.put(step.skill, step.to);
		}
		assertEquals(40, (int) reachedLevel.get("RANGED"));
		assertEquals(56, (int) reachedLevel.get("AGILITY"));
		assertEquals("STRONG", store.plan.focus);
	}

	/**
	 * Every level from each skill's level now (or its open goal's end) to the plan's level is in the queue, in order.
	 */
	private void assertQueueCovers(GoalEngine engine, Map<String, Integer> from)
	{
		Map<String, Integer> reached = new java.util.HashMap<>(from);
		for (Plan.Step step : engine.plan().queue)
		{
			assertEquals(step.skill, (int) reached.get(step.skill), step.from);
			assertEquals(engine.plan().method.get(step.skill), step.method);
			reached.put(step.skill, step.to);
		}
		for (Map.Entry<String, Integer> entry : engine.plan().target.entrySet())
		{
			assertEquals(entry.getKey(), entry.getValue(), reached.getOrDefault(entry.getKey(), entry.getValue()));
		}
	}

	private static Map<String, Integer> levels(Object... pairs)
	{
		Map<String, Integer> map = new java.util.LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			map.put(((Skill) pairs[i]).name(), (Integer) pairs[i + 1]);
		}
		return map;
	}

	private static Map<String, String> ways(Object... pairs)
	{
		Map<String, String> map = new java.util.LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			map.put(((Skill) pairs[i]).name(), (String) pairs[i + 1]);
		}
		return map;
	}

	@Test
	public void editPlanRaisesALevelAndAddsASkillKeepingTheOpenGoals()
	{
		want(Skill.AGILITY, 40, 50, Plan.ACTIVE);
		want(Skill.MINING, 30, 40, Plan.AFK);
		skillXp.put(Skill.COOKING, xp(20));
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(plan(3));
		Goal active = engine.active(Plan.ACTIVE);
		Goal afk = engine.active(Plan.AFK);
		engine.editPlan(levels(Skill.AGILITY, 60, Skill.MINING, 40, Skill.COOKING, 35),
			ways(Skill.AGILITY, Plan.ACTIVE, Skill.MINING, Plan.AFK, Skill.COOKING, Plan.ACTIVE), "Edited",
			List.of(), 0, null, 3, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1));
		assertEquals(active.id, engine.active(Plan.ACTIVE).id);
		assertEquals(afk.id, engine.active(Plan.AFK).id);
		assertEquals(60, (int) engine.plan().target.get("AGILITY"));
		assertEquals(20, (int) engine.plan().start.get("COOKING"));
		assertEquals(40, (int) engine.plan().start.get("AGILITY"));
		assertEquals("Edited", engine.plan().name);
		Map<String, Integer> from = levels(Skill.AGILITY, 40, Skill.MINING, 30, Skill.COOKING, 20);
		from.put(active.skill.name(), Experience.getLevelForXp(active.targetXp));
		from.put(afk.skill.name(), Experience.getLevelForXp(afk.targetXp));
		assertQueueCovers(engine, from);
	}

	@Test
	public void editPlanTakesOutASkillButKeepsOneThatIsDone()
	{
		want(Skill.AGILITY, 40, 45, Plan.ACTIVE);
		want(Skill.HERBLORE, 30, 50, Plan.ACTIVE);
		want(Skill.MINING, 30, 40, Plan.AFK);
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(plan(99));
		// Reach Agility completely, then edit the plan without it and without Mining
		while (engine.active(Plan.ACTIVE) != null && engine.active(Plan.ACTIVE).skill == Skill.AGILITY)
		{
			reach(engine, engine.active(Plan.ACTIVE));
		}
		if (Experience.getLevelForXp(skillXp.get(Skill.AGILITY)) < 45)
		{
			skillXp.put(Skill.AGILITY, xp(45));
			engine.onXp(Skill.AGILITY, xp(45));
		}
		engine.editPlan(levels(Skill.HERBLORE, 50), ways(Skill.HERBLORE, Plan.ACTIVE), null, List.of(), 0, null, 99,
			ProgressionPlannerConfig.Strategy.RANDOM, new Random(1));
		assertTrue(engine.plan().target.containsKey("AGILITY"));
		assertFalse(engine.plan().target.containsKey("MINING"));
		assertNull(engine.active(Plan.AFK));
		for (Plan.Step step : engine.plan().queue)
		{
			assertEquals("HERBLORE", step.skill);
		}
	}

	@Test
	public void editPlanMovesASkillToTheOtherMethodAndLowersALevel()
	{
		want(Skill.AGILITY, 40, 60, Plan.ACTIVE);
		want(Skill.MINING, 30, 60, Plan.AFK);
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(plan(99));
		assertEquals(Skill.AGILITY, engine.active(Plan.ACTIVE).skill);
		// Agility to AFK, Mining lowered to 31: both open goals make way
		engine.editPlan(levels(Skill.AGILITY, 60, Skill.MINING, 31), ways(Skill.AGILITY, Plan.AFK, Skill.MINING, Plan.AFK),
			null, List.of(), 0, null, 99, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1));
		assertNull(engine.active(Plan.ACTIVE));
		Goal afk = engine.active(Plan.AFK);
		assertNotNull(afk);
		assertTrue(Experience.getLevelForXp(afk.targetXp) <= (afk.skill == Skill.MINING ? 31 : 60));
		Map<String, Integer> from = levels(Skill.AGILITY, 40, Skill.MINING, 30);
		from.put(afk.skill.name(), Experience.getLevelForXp(afk.targetXp));
		assertQueueCovers(engine, from);
	}

	@Test
	public void xpGoalsBecomeGoalsOfThatMuchXp()
	{
		want(Skill.MINING, 80, 90, Plan.AFK);
		GoalEngine engine = engine();
		engine.setSynced(true);
		Plan plan = Plan.of(targets, methods, skillXp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1), 0,
			new Plan.Kind(ProgressionPlannerConfig.GoalType.XP, 70));
		Plan.Step first = plan.queue.get(0);
		engine.setPlan(plan);
		Goal goal = engine.active(Plan.AFK);
		assertTrue(goal.xpGoal);
		assertEquals(first.toXp, goal.targetXp);
		assertEquals(Plan.name(Skill.MINING) + " +" + Ui.xpAmount(first.toXp - first.fromXp) + " XP", goal.describe());
		assertTrue(goal.endLabel().startsWith("+"));
		// Reaching it starts the next XP goal where this one ended
		reach(engine, goal);
		Goal next = engine.active(Plan.AFK);
		assertTrue(next.xpGoal);
		assertEquals(goal.targetXp, next.startXp);
	}

	private GoalEngine xpEngine()
	{
		want(Skill.MINING, 90, 99, Plan.AFK);
		want(Skill.FISHING, 90, 99, Plan.AFK);
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(Plan.of(targets, methods, skillXp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(2), 0,
			new Plan.Kind(ProgressionPlannerConfig.GoalType.XP, 70)));
		return engine;
	}

	@Test
	public void anXpGoalStaysAnXpGoalWhenItsSkillSwitchesMethod()
	{
		GoalEngine engine = xpEngine();
		Goal open = engine.active(Plan.AFK);
		assertTrue(open.xpGoal);
		engine.switchMethod(open.skill, Plan.ACTIVE);
		// Its XP is still planned, as an XP goal from the XP now to where it ended
		Goal moved = engine.active(Plan.ACTIVE);
		assertNotNull(moved);
		assertEquals(open.skill, moved.skill);
		assertTrue(moved.xpGoal);
		assertEquals(open.targetXp, moved.targetXp);
	}

	@Test
	public void anXpGoalStaysAnXpGoalWhenReplaced()
	{
		GoalEngine engine = xpEngine();
		Goal open = engine.active(Plan.AFK);
		Plan.Step other = null;
		for (Plan.Step step : engine.plan().upcoming(Plan.AFK))
		{
			if (!step.skill.equals(open.skill.name()))
			{
				other = step;
				break;
			}
		}
		assertNotNull(other);
		engine.replaceWith(open.id, other);
		boolean kept = false;
		for (Plan.Step step : engine.plan().queue)
		{
			kept |= step.skill.equals(open.skill.name()) && step.xpGoal() && step.toXp == open.targetXp;
		}
		assertTrue(kept);
	}

	@Test
	public void savingThePlanKeepsTheRestOfAnXpGoal()
	{
		GoalEngine engine = xpEngine();
		Goal open = engine.active(Plan.AFK);
		PanelData data = new PanelData();
		engine.fill(data);
		Plan.Step first = data.plan.queue.get(0);
		assertEquals(open.skill.name(), first.skill);
		assertTrue(first.xpGoal());
		assertEquals(open.currentXp, first.fromXp);
		assertEquals(open.targetXp, first.toXp);
	}

	@Test
	public void editPlanDropsAnXpGoalThatGoesPastALowerLevel()
	{
		want(Skill.MINING, 80, 90, Plan.AFK);
		GoalEngine engine = engine();
		engine.setSynced(true);
		engine.setPlan(Plan.of(targets, methods, skillXp, 0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1), 0,
			new Plan.Kind(ProgressionPlannerConfig.GoalType.XP, 70)));
		Goal open = engine.active(Plan.AFK);
		int level = Experience.getLevelForXp(open.targetXp);
		// The goal ends within this level, past its start: lowering the plan to that level must drop it
		assertTrue(open.targetXp > Experience.getXpForLevel(level));
		engine.editPlan(levels(Skill.MINING, Math.max(81, level)), ways(Skill.MINING, Plan.AFK), null, List.of(), 0, null,
			0, ProgressionPlannerConfig.Strategy.RANDOM, new Random(1));
		Goal now = engine.active(Plan.AFK);
		assertTrue(now == null || now.targetXp <= Experience.getXpForLevel(Math.max(81, level)));
	}

	@Test
	public void upcomingGoalsReachedElsewhereAreDropped()
	{
		want(Skill.ATTACK, 40, 46, Plan.ACTIVE);
		want(Skill.THIEVING, 20, 26, Plan.ACTIVE);
		want(Skill.FISHING, 30, 36, Plan.AFK);
		GoalEngine engine = engine();
		engine.syncAll();
		engine.setPlan(plan(2));
		Goal open = engine.active(Plan.ACTIVE);
		Skill other = open.skill == Skill.ATTACK ? Skill.THIEVING : Skill.ATTACK;
		int otherTarget = other == Skill.ATTACK ? 46 : 26;
		assertTrue(engine.plan().upcoming(Plan.ACTIVE).stream().anyMatch(step -> step.skill() == other));

		// Logged out, the other skill's levels reached on mobile, logged in again: the XP is read at the sync
		engine.setSynced(false);
		skillXp.put(other, xp(otherTarget));
		engine.syncAll();
		assertEquals(Goal.Status.CURRENT, find(engine, open.id).status);
		assertTrue(engine.plan().upcoming(Plan.ACTIVE).stream().noneMatch(step -> step.skill() == other));
		assertTrue(engine.plan().upcoming(Plan.ACTIVE).stream().anyMatch(step -> step.skill() == open.skill));

		// XP while playing that reaches upcoming goals drops them too
		Skill afk = engine.active(Plan.AFK).skill;
		assertFalse(engine.plan().upcoming(Plan.AFK).isEmpty());
		skillXp.put(afk, xp(34));
		engine.onXp(afk, xp(34));
		assertTrue(engine.plan().upcoming(Plan.AFK).stream().allMatch(step -> step.targetXp() > xp(34)));
		assertEquals(1, engine.plan().upcoming(Plan.AFK).size());
	}
}
