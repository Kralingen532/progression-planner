package com.progressionplanner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/**
 * The goals of the current account. They all come from the plan ("New plan"): there is always one active goal and
 * one AFK goal, the next step of the plan for each training method, as long as there are steps left. Tracks their
 * XP and lets you swap a goal with an upcoming one. When every goal of the plan is reached, the plan is complete.
 * (XP per hour is tracked per skill in SkillSession, like RuneLite's XP Tracker.)
 * Has no Swing or RuneLite client code, so it can be tested on its own.
 *
 * Only call it from the client thread; the panel gets a copy of the goals through fill().
 */
final class GoalEngine
{
	static final int HISTORY_LIMIT = 300;
	// "Never pause": long enough, while leaving room to add it to a time without overflowing
	static final long NEVER_PAUSE = 100L * 365 * 24 * 3_600_000L;

	private final DataStore store;
	// Owned by the plugin, read here
	private final Map<Skill, Integer> skillXp;

	private final List<Goal> goals = new CopyOnWriteArrayList<>();
	// Plans that are over, oldest first (History tab)
	private final List<PlanRecord> history = new CopyOnWriteArrayList<>();
	// Told about every reached goal, and with null when the whole plan is done
	private Consumer<Goal> onReached = goal ->
	{
	};
	private volatile Plan plan;
	private volatile boolean synced;
	private volatile boolean dirty;
	// Only the XP of open goals changed: saved when logging out or stopping, not every minute (the XP is read again
	// from the game at every login anyway)
	private volatile boolean xpDirty;

	GoalEngine(DataStore store, Map<Skill, Integer> skillXp)
	{
		this.store = store;
		this.skillXp = skillXp;
	}

	// ------------------------------------------------------------------ loading and saving

	/**
	 * Loads the plan and goals of the current account.
	 */
	void load()
	{
		plan = store.loadPlan();
		goals.clear();
		goals.addAll(store.loadGoals());
		history.clear();
		history.addAll(store.loadHistory());
		// Goals of older versions (other goal types, skipped or deferred goals) are read as null and dropped, and so
		// are goals with XP no skill can have (a damaged save): the panel could not show them
		dirty = goals.removeIf(goal -> goal.status == null || goal.type != Goal.Type.SKILL || goal.skill == null
			|| !possibleXp(goal.startXp) || !possibleXp(goal.currentXp) || !possibleXp(goal.targetXp)
			|| goal.startXp > goal.targetXp);
	}

	/**
	 * Saves the plan and goals. Synchronized, so two saves (a game tick and RuneLite stopping) never write at once.
	 */
	synchronized void save()
	{
		store.saveGoals(goals);
		store.savePlan(plan);
		dirty = false;
		xpDirty = false;
	}

	/**
	 * Saves when a goal or the plan changed (called regularly while playing).
	 */
	synchronized void saveIfDirty()
	{
		if (dirty)
		{
			save();
		}
	}

	/**
	 * Saves when anything changed, also only the XP of open goals (when logging out, switching account or stopping).
	 */
	synchronized void flush()
	{
		if (dirty || xpDirty)
		{
			save();
		}
	}

	void clear()
	{
		plan = null;
		goals.clear();
		history.clear();
		synced = false;
	}

	/**
	 * Called for every goal reached, and with null when every goal of the plan is reached.
	 */
	void setOnReached(Consumer<Goal> onReached)
	{
		this.onReached = onReached;
	}

	/**
	 * False until all skill XP has been read after logging in. No goals are made before that.
	 */
	void setSynced(boolean synced)
	{
		this.synced = synced;
	}

	/**
	 * Copies the goals and the plan into the panel's data. The plan copy also holds what is left of the open goals
	 * at the front of its queue, so "Save current plan" and "Copy code" keep every level still to train.
	 */
	void fill(PanelData data)
	{
		for (Goal goal : goals)
		{
			data.goals.add(goal.copy());
		}
		for (PlanRecord record : history)
		{
			data.history.add(record.copy());
		}
		Plan current = plan;
		data.plan = current == null ? null : snapshot(current);
		if (current != null)
		{
			data.planComplete = current.complete();
			for (int i = 0; i < current.queue.size(); i++)
			{
				Plan.Step copy = current.queue.get(i).copy();
				copy.position = i;
				data.upcoming.add(copy);
			}
		}
	}

	Plan plan()
	{
		return plan;
	}

	/**
	 * A copy of the plan with what is left of each open goal put back at the front of the queue.
	 */
	private Plan snapshot(Plan current)
	{
		Plan copy = current.copy();
		int index = 0;
		for (String method : Plan.METHODS)
		{
			Goal open = active(method);
			if (open == null || open.skill == null)
			{
				continue;
			}
			Plan.Step rest = stepFor(open, open.method);
			if (rest != null)
			{
				copy.queue.add(index++, rest);
			}
		}
		return copy;
	}

	List<Goal> active()
	{
		List<Goal> result = new ArrayList<>();
		for (Goal goal : goals)
		{
			if (goal.status == Goal.Status.CURRENT)
			{
				result.add(goal);
			}
		}
		return result;
	}

	/**
	 * The open goal of a training method, or null.
	 */
	Goal active(String method)
	{
		for (Goal goal : active())
		{
			if (method.equals(goal.method))
			{
				return goal;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ the plan

	/**
	 * Sets a new plan (or with null, none). Open goals of the old plan are dropped, and the first active and AFK
	 * goal of the new plan start right away.
	 */
	void setPlan(Plan newPlan)
	{
		archive(plan, newPlan == null ? PlanRecord.CLEARED : PlanRecord.REPLACED, System.currentTimeMillis());
		plan = newPlan;
		goals.removeIf(Goal::isOpen);
		dirty = true;
		fillSlots();
		save();
	}

	/**
	 * Puts a plan that is over in the history, with the goals reached in it and the levels they gained. A plan in
	 * which nothing was reached is left out, so trying a plan for a moment leaves no trace.
	 */
	private void archive(Plan old, String outcome, long now)
	{
		if (old == null || old.createdAt <= 0)
		{
			return;
		}
		long end = old.complete() ? old.completedAt : now;
		// Goals already counted for the plan before (reached in the same moment) are not counted twice
		long start = old.createdAt;
		if (!history.isEmpty())
		{
			start = Math.max(start, history.get(history.size() - 1).endedAt + 1);
		}
		int reached = 0;
		int levels = 0;
		for (Goal goal : goals)
		{
			if (goal.status == Goal.Status.COMPLETED && goal.completedAt >= start && goal.completedAt <= end)
			{
				reached++;
				levels += Math.max(0, Experience.getLevelForXp(goal.targetXp) - Experience.getLevelForXp(goal.startXp));
			}
		}
		if (reached == 0 && !old.complete())
		{
			return;
		}
		history.add(new PlanRecord(old.name, Math.min(start, end), end,
			old.complete() ? PlanRecord.COMPLETED : outcome, reached, levels));
		while (history.size() > DataStore.MAX_HISTORY)
		{
			history.remove(0);
		}
		store.saveHistory(history);
	}

	/**
	 * Deletes a plan from the history, with the goals reached in it.
	 */
	void removeFromHistory(long startedAt, long endedAt)
	{
		PlanRecord found = null;
		for (PlanRecord record : history)
		{
			if (record.startedAt == startedAt && record.endedAt == endedAt)
			{
				found = record;
			}
		}
		if (found == null)
		{
			return;
		}
		PlanRecord record = found;
		history.remove(record);
		goals.removeIf(goal -> goal.status == Goal.Status.COMPLETED && record.contains(goal.completedAt));
		store.saveHistory(history);
		save();
	}

	/**
	 * Gives the plan another name (null or empty: no name).
	 */
	void renamePlan(String name)
	{
		if (plan != null)
		{
			plan.name = name == null || name.isBlank() ? null : DataStore.cleanName(name);
			dirty = true;
			save();
		}
	}

	/**
	 * Keeps one active and one AFK goal open, each the next step of its queue. A method whose queue is empty gets no
	 * goal. When there are no open goals and no steps left, the plan is complete. Without a plan (or with a complete
	 * one) there are no open goals.
	 */
	void fillSlots()
	{
		if (!synced)
		{
			return;
		}
		Plan current = plan;
		boolean changed = false;

		for (Goal goal : goals)
		{
			boolean fits = current != null && !current.complete() && goal.skill != null && goal.method != null;
			if (goal.isOpen() && !fits)
			{
				goals.remove(goal);
				changed = true;
			}
		}

		if (current != null && !current.complete())
		{
			for (String method : Plan.METHODS)
			{
				if (active(method) == null)
				{
					Plan.Step step = current.take(method, skillXp);
					if (step != null)
					{
						Goal goal = goalFor(step);
						goals.add(goal);
						changed = true;
					}
				}
			}
			if (active().isEmpty() && current.queue.isEmpty())
			{
				current.completedAt = System.currentTimeMillis();
				onReached.accept(null);
				changed = true;
			}
		}

		if (changed)
		{
			dirty = true;
			trimHistory();
			save();
		}
	}

	/**
	 * What is left of an open goal, as a step for the queue (when it goes back: Replace with, Switch, saving the
	 * plan). An XP goal stays an XP goal, from the XP now to its end; null when nothing is left.
	 */
	static Plan.Step stepFor(Goal goal, String method)
	{
		if (goal.skill == null || goal.currentXp >= goal.targetXp)
		{
			return null;
		}
		int level = Experience.getLevelForXp(goal.currentXp);
		int to = Experience.getLevelForXp(goal.targetXp);
		if (goal.xpGoal)
		{
			Plan.Step step = new Plan.Step(goal.skill.name(), level, to, method);
			step.fromXp = goal.currentXp;
			step.toXp = goal.targetXp;
			return step;
		}
		return level < to ? new Plan.Step(goal.skill.name(), level, to, method) : null;
	}

	private Goal goalFor(Plan.Step step)
	{
		Skill skill = step.skill();
		int xp = skillXp.getOrDefault(skill, Experience.getXpForLevel(step.from));
		Goal goal = new Goal();
		goal.type = Goal.Type.SKILL;
		goal.status = Goal.Status.CURRENT;
		goal.skill = skill;
		goal.method = step.method;
		goal.createdAt = System.currentTimeMillis();
		goal.startXp = xp;
		goal.currentXp = xp;
		goal.targetXp = step.targetXp();
		goal.xpGoal = step.xpGoal();
		goal.xpAmount = step.xpGoal() ? step.toXp - step.fromXp : 0;
		goal.title = goal.describe();
		return goal;
	}

	/**
	 * Moves an upcoming goal to the place of another one, after dragging it. The goals are looked up here, not taken
	 * by their place: the queue may have changed since the panel showed them (a goal reached meanwhile).
	 */
	void moveStep(Plan.Step moved, Plan.Step onto)
	{
		Plan current = plan;
		int from = current == null ? -1 : current.indexOf(moved);
		int to = current == null ? -1 : current.indexOf(onto);
		if (from >= 0 && to >= 0)
		{
			current.move(from, to);
			dirty = true;
			save();
		}
	}

	// ------------------------------------------------------------------ progress

	/**
	 * Called once after logging in, when skillXp holds the XP of every skill.
	 */
	void syncAll()
	{
		synced = true;
		if (plan != null)
		{
			plan.dropReached(skillXp);
		}
		for (Skill skill : Skill.values())
		{
			Integer xp = skillXp.get(skill);
			if (skill != Skill.OVERALL && xp != null)
			{
				updateXp(skill, xp);
			}
		}
		fillSlots();
		save();
	}

	/**
	 * New XP for a skill: updates its open goal and starts the next goal when it is reached.
	 */
	void onXp(Skill skill, int xp)
	{
		// Before syncAll the goals may still be those of the account logged in before (the account's own goals are
		// loaded when RuneLite knows which account it is): XP must not touch them. syncAll reads every skill anyway.
		if (!synced)
		{
			return;
		}
		boolean completed = updateXp(skill, xp);
		// Upcoming goals this XP already reaches are dropped (the open goal is handled by updateXp)
		boolean dropped = plan != null && plan.dropReached(skillXp);
		if (completed || dropped)
		{
			fillSlots();
			save();
		}
	}

	private boolean updateXp(Skill skill, int xp)
	{
		boolean completedAny = false;
		for (Goal goal : goals)
		{
			if (!goal.isOpen() || goal.skill != skill)
			{
				continue;
			}
			if (goal.currentXp != xp)
			{
				goal.currentXp = xp;
				xpDirty = true;
			}
			if (xp >= goal.targetXp)
			{
				goal.status = Goal.Status.COMPLETED;
				goal.completed = true;
				goal.completedAt = System.currentTimeMillis();
				dirty = true;
				completedAny = true;
				onReached.accept(goal);
			}
		}
		return completedAny;
	}

	// ------------------------------------------------------------------ replace

	/**
	 * Swaps an open goal with an upcoming goal of the same method: the upcoming goal
	 * starts now, and what is left of the open goal takes its place in the queue.
	 */
	void replaceWith(String id, Plan.Step wanted)
	{
		Goal goal = findById(id);
		Plan current = plan;
		// Looked up here, not taken by its place: the queue may have changed since the panel showed it
		int position = current == null || wanted == null ? -1 : current.indexOf(wanted);
		if (goal == null || !goal.isOpen() || position < 0)
		{
			return;
		}
		Plan.Step chosen = current.queue.get(position);
		if (!chosen.method.equals(goal.method))
		{
			return;
		}
		goals.remove(goal);
		Plan.Step rest = stepFor(goal, goal.method);
		if (rest != null)
		{
			current.queue.set(position, rest);
		}
		else
		{
			current.queue.remove(position);
		}
		Goal started = goalFor(chosen);
		goals.add(started);
		dirty = true;
		// The chosen goal may already be reached (levels gained since the plan was made): complete it now, not at the
		// next XP drop of that skill
		if (updateXp(started.skill, started.currentXp))
		{
			fillSlots();
		}
		save();
	}

	/**
	 * Notes when quests or diaries of the plan were seen done (for "Recently reached"): its own, and the quests of
	 * the chain before them that were still to do; each only the first time.
	 */
	void markFinished(java.util.Collection<String> done, java.util.Collection<String> chain, long now)
	{
		Plan current = plan;
		if (current == null || current.sources.isEmpty())
		{
			return;
		}
		// The plan's own quests and diaries, and the quests that were still to do before them
		java.util.Set<String> watched = new java.util.LinkedHashSet<>(current.sources);
		watched.addAll(chain);
		boolean changed = false;
		for (String key : watched)
		{
			if (done.contains(key) && !current.finishedAt.containsKey(key) && Requirements.get(key) != null)
			{
				current.finishedAt.put(key, now);
				changed = true;
			}
		}
		if (changed)
		{
			dirty = true;
			save();
		}
	}

	/**
	 * Puts the upcoming goals of the plan in a new order with checkpoint focus (see Plan.refocus). The open goals stay
	 * as they are; the upcoming goals start where they end.
	 */
	void refocus(List<Plan.Focus> focus, double chance, String mode, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, java.util.Random random)
	{
		refocus(focus, chance, mode, maxStep, strategy, random, Plan.Kind.LEVELS);
	}

	void refocus(List<Plan.Focus> focus, double chance, String mode, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, java.util.Random random, Plan.Kind kind)
	{
		Plan current = plan;
		if (current == null || current.complete())
		{
			return;
		}
		Map<Skill, Integer> levels = new java.util.EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Integer> entry : skillXp.entrySet())
		{
			levels.put(entry.getKey(), Experience.getLevelForXp(Math.max(0, entry.getValue())));
		}
		for (Goal goal : goals)
		{
			if (goal.isOpen() && goal.skill != null)
			{
				levels.merge(goal.skill, Experience.getLevelForXp(goal.targetXp), Math::max);
			}
		}
		current.refocus(focus, chance, mode, levels, xpAfterOpenGoals(), maxStep, strategy, random, kind);
		dirty = true;
		save();
	}

	/**
	 * The XP of every skill when its open goal is reached: where the upcoming goals of that skill start.
	 */
	private Map<Skill, Integer> xpAfterOpenGoals()
	{
		Map<Skill, Integer> xp = new java.util.EnumMap<>(Skill.class);
		xp.putAll(skillXp);
		for (Goal goal : goals)
		{
			if (goal.isOpen() && goal.skill != null)
			{
				xp.merge(goal.skill, goal.targetXp, Math::max);
			}
		}
		return xp;
	}

	/**
	 * Changes the plan without starting over ("Edit plan"): the levels wanted and the training methods per skill.
	 * A skill left out is taken out of the plan, unless its level is already reached (then it stays, as done). New
	 * skills start at their level now. Open goals stay unless their skill was taken out, trains the other way now,
	 * or goes past the new level; goals reached and the plan's history stay. The upcoming goals are made again
	 * (with checkpoint focus when focus is given; mode is the focus they were made with, null when not known yet).
	 */
	void editPlan(Map<String, Integer> target, Map<String, String> method, String name, List<Plan.Focus> focus,
		double chance, String mode, int maxStep, ProgressionPlannerConfig.Strategy strategy, java.util.Random random)
	{
		editPlan(target, method, name, focus, chance, mode, maxStep, strategy, random, Plan.Kind.LEVELS);
	}

	void editPlan(Map<String, Integer> target, Map<String, String> method, String name, List<Plan.Focus> focus,
		double chance, String mode, int maxStep, ProgressionPlannerConfig.Strategy strategy, java.util.Random random,
		Plan.Kind kind)
	{
		Plan current = plan;
		if (current == null || current.complete() || target.isEmpty())
		{
			return;
		}
		Map<String, Integer> newTarget = new java.util.LinkedHashMap<>();
		Map<String, String> newMethod = new java.util.LinkedHashMap<>();
		for (Map.Entry<String, Integer> entry : current.target.entrySet())
		{
			Skill skill = Plan.skill(entry.getKey());
			// A skill already done stays in the plan as done when it is not in the window any more
			if (skill != null && !target.containsKey(entry.getKey())
				&& Experience.getLevelForXp(skillXp.getOrDefault(skill, 0)) >= entry.getValue())
			{
				newTarget.put(entry.getKey(), entry.getValue());
				newMethod.put(entry.getKey(), current.method.getOrDefault(entry.getKey(), Plan.ACTIVE));
			}
		}
		for (Map.Entry<String, Integer> entry : target.entrySet())
		{
			if (Plan.skill(entry.getKey()) == null || !method.containsKey(entry.getKey()))
			{
				continue;
			}
			newTarget.put(entry.getKey(), Math.max(1, Math.min(99, entry.getValue())));
			newMethod.put(entry.getKey(), Plan.AFK.equals(method.get(entry.getKey())) ? Plan.AFK : Plan.ACTIVE);
		}
		// Open goals that no longer fit the plan make way
		for (Goal goal : goals)
		{
			if (!goal.isOpen() || goal.skill == null)
			{
				continue;
			}
			String key = goal.skill.name();
			Integer wanted = newTarget.get(key);
			if (wanted == null || !newMethod.get(key).equals(goal.method)
				|| goal.targetXp > Experience.getXpForLevel(wanted))
			{
				goals.remove(goal);
			}
		}
		// Start levels: kept for skills that stay, the level now for new ones
		Map<String, Integer> newStart = new java.util.LinkedHashMap<>();
		for (String key : newTarget.keySet())
		{
			Integer start = current.start.get(key);
			newStart.put(key, start != null ? start
				: Experience.getLevelForXp(skillXp.getOrDefault(Plan.skill(key), 0)));
		}
		current.target = newTarget;
		current.method = newMethod;
		current.start = newStart;
		if (name != null)
		{
			current.name = DataStore.cleanName(name);
		}
		Map<Skill, Integer> levels = new java.util.EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Integer> entry : skillXp.entrySet())
		{
			levels.put(entry.getKey(), Experience.getLevelForXp(Math.max(0, entry.getValue())));
		}
		for (Goal goal : goals)
		{
			if (goal.isOpen() && goal.skill != null)
			{
				levels.merge(goal.skill, Experience.getLevelForXp(goal.targetXp), Math::max);
			}
		}
		current.refocus(focus == null ? List.of() : focus, chance, mode, levels, xpAfterOpenGoals(), maxStep, strategy,
			random, kind);
		dirty = true;
		fillSlots();
		save();
	}

	/**
	 * Trains a skill of the plan the other way from now on: Active becomes AFK or the other way round. Its upcoming
	 * goals move to the other list in the same order, and an open goal of the skill goes back in front of that list
	 * with what is left of it: it starts right away when that list has no open goal, otherwise it is next. The goal
	 * it leaves open is taken by the next goal of its old list.
	 */
	void switchMethod(Skill skill, String method)
	{
		Plan current = plan;
		if (skill == null || current == null || current.complete() || !Plan.ACTIVE.equals(method) && !Plan.AFK.equals(method)
			|| !current.method.containsKey(skill.name()) || method.equals(current.method.get(skill.name())))
		{
			return;
		}
		current.method.put(skill.name(), method);
		for (Plan.Step step : current.queue)
		{
			if (skill.name().equals(step.skill))
			{
				step.method = method;
			}
		}
		for (Goal goal : goals)
		{
			if (goal.isOpen() && goal.skill == skill)
			{
				goals.remove(goal);
				Plan.Step rest = stepFor(goal, method);
				if (rest != null)
				{
					current.queue.add(0, rest);
				}
			}
		}
		dirty = true;
		fillSlots();
		save();
	}

	/**
	 * Deletes a goal for good (from the history).
	 */
	void remove(String id)
	{
		Goal goal = findById(id);
		if (goal != null && !goal.isOpen())
		{
			goals.remove(goal);
			// The plan it was reached in counts one goal (and its levels) less
			for (PlanRecord record : history)
			{
				if (goal.status == Goal.Status.COMPLETED && record.contains(goal.completedAt))
				{
					record.goals = Math.max(0, record.goals - 1);
					record.levels = Math.max(0, record.levels - Math.max(0,
						Experience.getLevelForXp(goal.targetXp) - Experience.getLevelForXp(goal.startXp)));
					store.saveHistory(history);
					break;
				}
			}
			dirty = true;
			save();
		}
	}

	void clearHistory()
	{
		goals.removeIf(goal -> goal.status == Goal.Status.COMPLETED);
		history.clear();
		store.saveHistory(history);
		save();
	}

	// ------------------------------------------------------------------ helpers

	static final int MAX_XP = 200_000_000;

	private static boolean possibleXp(int xp)
	{
		return xp >= 0 && xp <= MAX_XP;
	}

	/**
	 * Time without XP before a skill's tracker pauses; "0 minutes" in the settings means never.
	 */
	static long pauseMillis(int minutes)
	{
		return minutes <= 0 ? NEVER_PAUSE : minutes * 60_000L;
	}

	private void trimHistory()
	{
		List<Goal> history = new ArrayList<>();
		for (Goal goal : goals)
		{
			if (goal.status == Goal.Status.COMPLETED)
			{
				history.add(goal);
			}
		}
		if (history.size() <= HISTORY_LIMIT)
		{
			return;
		}
		history.sort(Comparator.comparingLong(goal -> goal.completedAt));
		for (int i = 0; i < history.size() - HISTORY_LIMIT; i++)
		{
			goals.remove(history.get(i));
		}
	}

	private Goal findById(String id)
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
}
