package com.progressionplanner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/**
 * The skilling goal made with "New plan": a level to reach for each chosen skill, trained actively or AFK. It is
 * cut into small steps ("Mining 41 -> 43") in a queue per training method, mixed over the skills by the chosen skill
 * order, so you never grind one skill for long. There is always one active and one AFK goal: the first step of each
 * queue. The rest of the queue is shown as upcoming goals.
 * Saved as JSON per account; skills are stored by name.
 */
final class Plan
{
	static final String ACTIVE = "ACTIVE";
	static final String AFK = "AFK";
	static final String[] METHODS = {ACTIVE, AFK};
	// The most upcoming goals a list can have: one per skill (every skill but Overall)
	static final int MAX_UPCOMING = 24;

	/**
	 * One small goal in the queue.
	 */
	static final class Step
	{
		String skill;
		int from;
		int to;
		String method;
		// An XP goal ("+150k XP"): the XP it starts and ends at; 0 for a goal of whole levels (from and to). For an
		// XP goal, from and to are the levels at those XP
		int fromXp;
		int toXp;
		// The quest or diary (its key) this goal trains toward with checkpoint focus: it ends at the level that
		// checkpoint needs. Null for an ordinary goal
		String checkpoint;
		// Place in the queue when the panel got it (the panel itself finds a step by its skill, levels and method);
		// not saved
		transient int position;

		Step()
		{
		}

		Step(String skill, int from, int to, String method)
		{
			this.skill = skill;
			this.from = from;
			this.to = to;
			this.method = method;
		}

		/**
		 * Whether this is an XP goal ("+150k XP") rather than a goal of whole levels.
		 */
		boolean xpGoal()
		{
			return toXp > 0;
		}

		/**
		 * The XP this goal ends at.
		 */
		int targetXp()
		{
			return toXp > 0 ? toXp : Experience.getXpForLevel(Math.max(1, Math.min(99, to)));
		}

		/**
		 * "Lv 41 / 43", or "+150k XP" for an XP goal.
		 */
		String amount()
		{
			return toXp > 0 ? "+" + Ui.xpAmount(toXp - fromXp) + " XP" : "Lv " + from + " / " + to;
		}

		/**
		 * "Mining 41 → 43", or "Mining +150k XP" for an XP goal.
		 */
		String describe()
		{
			Skill known = skill();
			String name = known == null ? skill : name(known);
			return toXp > 0 ? name + " +" + Ui.xpAmount(toXp - fromXp) + " XP"
				: name + " " + from + " " + Ui.ARROW + " " + to;
		}

		Step copy()
		{
			Step copy = new Step(skill, from, to, method);
			copy.fromXp = fromXp;
			copy.toXp = toXp;
			copy.checkpoint = checkpoint;
			return copy;
		}

		Skill skill()
		{
			return Plan.skill(skill);
		}
	}

	// Skill name -> level when the plan was made, the level wanted, and "ACTIVE" or "AFK"
	Map<String, Integer> start = new LinkedHashMap<>();
	Map<String, Integer> target = new LinkedHashMap<>();
	Map<String, String> method = new LinkedHashMap<>();
	// Steps still to come, in order (both methods mixed; each method takes its own first step)
	List<Step> queue = new ArrayList<>();
	long createdAt;
	// Set when every goal of the plan is reached
	long completedAt;
	// The plan's name, shown at the top of the Plan tab ("Barrows gloves"); null when it has none
	String name;
	// The quests and diaries the plan was made for (their keys in Requirements), shown as checkpoints; empty for a
	// plan of your own
	List<String> sources = new ArrayList<>();
	// When a quest or diary of the plan was seen done, per key (for "Recently reached")
	Map<String, Long> finishedAt = new LinkedHashMap<>();
	// The checkpoint focus the queue was put in order with (a CheckpointFocus name); null: none
	String focus;

	/**
	 * A checkpoint the queue can lean toward: its key and the level it needs per skill. In the order to train for
	 * them, the quests to do first before the quests that need them.
	 */
	static final class Focus
	{
		final String key;
		final Map<Skill, Integer> levels;

		Focus(String key, Map<Skill, Integer> levels)
		{
			this.key = key;
			this.levels = levels;
		}
	}

	/**
	 * Which goals the plan makes (setting "Goals"): whole levels, XP amounts, both mixed, or XP from a level on.
	 */
	static final class Kind
	{
		static final Kind LEVELS = new Kind(ProgressionPlannerConfig.GoalType.LEVELS, 70);

		final ProgressionPlannerConfig.GoalType type;
		final int fromLevel;

		Kind(ProgressionPlannerConfig.GoalType type, int fromLevel)
		{
			this.type = type == null ? ProgressionPlannerConfig.GoalType.LEVELS : type;
			this.fromLevel = Math.max(1, Math.min(99, fromLevel));
		}

		/**
		 * Whether the next goal of a skill at this level is an XP goal. Only Mixed uses the random.
		 */
		boolean xpGoal(int level, Random random)
		{
			switch (type)
			{
				case XP:
					return true;
				case FROM_LEVEL:
					return level >= fromLevel;
				case MIXED:
					return random.nextBoolean();
				default:
					return false;
			}
		}
	}

	// Levels and the size of an XP goal there with the smart goal size; between them it goes up evenly
	private static final int[][] XP_SIZES = {{1, 20_000}, {10, 20_000}, {50, 100_000}, {80, 300_000}, {95, 400_000},
		{99, 400_000}};

	/**
	 * The XP of an XP goal starting at this level. Smart (maxStep 0): about 20k at level 10, 100k at 50, 300k at 80
	 * and 400k at 95, a little more or less each time. Fixed: the XP of 1 up to maxStep levels from here. Rounded to
	 * a round number (1k, 5k or 10k).
	 */
	static int xpGoalSize(int level, int maxStep, Random random)
	{
		double size;
		if (maxStep <= 0)
		{
			double base = XP_SIZES[XP_SIZES.length - 1][1];
			for (int i = 1; i < XP_SIZES.length; i++)
			{
				if (level <= XP_SIZES[i][0])
				{
					int[] low = XP_SIZES[i - 1];
					int[] high = XP_SIZES[i];
					double part = (level - low[0]) / (double) Math.max(1, high[0] - low[0]);
					base = low[1] + Math.max(0, Math.min(1, part)) * (high[1] - low[1]);
					break;
				}
			}
			size = base * (0.8 + 0.4 * random.nextDouble());
		}
		else
		{
			int levels = 1 + random.nextInt(maxStep);
			int end = Math.min(99, level + levels);
			size = Experience.getXpForLevel(end) - Experience.getXpForLevel(Math.min(98, level));
		}
		int step = size < 10_000 ? 1_000 : size < 100_000 ? 5_000 : 10_000;
		return (int) Math.max(1_000, Math.round(size / step) * step);
	}

	/**
	 * A plan for the chosen skills: level wanted and training method per skill. Skills already at (or above) the
	 * level are left out. Null when nothing is left.
	 */
	static Plan of(Map<Skill, Integer> targets, Map<Skill, String> methods, Map<Skill, Integer> skillXp, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, Random random, long now)
	{
		return of(targets, methods, skillXp, maxStep, strategy, random, now, Kind.LEVELS);
	}

	static Plan of(Map<Skill, Integer> targets, Map<Skill, String> methods, Map<Skill, Integer> skillXp, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, Random random, long now, Kind kind)
	{
		Plan plan = new Plan();
		for (Map.Entry<Skill, Integer> entry : targets.entrySet())
		{
			Integer xp = skillXp.get(entry.getKey());
			if (xp == null || entry.getKey() == Skill.OVERALL)
			{
				continue;
			}
			int level = Experience.getLevelForXp(xp);
			int wanted = Math.min(99, entry.getValue());
			if (wanted <= level)
			{
				continue;
			}
			String name = entry.getKey().name();
			plan.start.put(name, level);
			plan.target.put(name, wanted);
			plan.method.put(name, AFK.equals(methods.get(entry.getKey())) ? AFK : ACTIVE);
		}
		if (plan.target.isEmpty())
		{
			return null;
		}
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Integer> entry : skillXp.entrySet())
		{
			levels.put(entry.getKey(), Experience.getLevelForXp(Math.max(0, entry.getValue())));
		}
		for (String method : METHODS)
		{
			plan.queue.addAll(steps(plan, method, plan.start, levels, skillXp, Math.max(0, maxStep), strategy, random,
				List.of(), 0, kind));
		}
		plan.createdAt = now;
		return plan;
	}

	/**
	 * Puts the steps still to come in a new order, leaning toward the checkpoints: with this chance the next goal is a
	 * skill the first checkpoint not yet reached still needs (ending at the level it needs), otherwise another skill of
	 * the plan. Every skill starts at its level in "levels": the levels when the open goals are reached. With no focus (or chance 0) the order is the plain skill order again.
	 */
	void refocus(List<Focus> focusOrder, double chance, String mode, Map<Skill, Integer> levels, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, Random random)
	{
		refocus(focusOrder, chance, mode, levels, null, maxStep, strategy, random, Kind.LEVELS);
	}

	/**
	 * The same, with the XP each skill is at (after the open goals; null: the start of its level) and the kind of
	 * goals to make.
	 */
	void refocus(List<Focus> focusOrder, double chance, String mode, Map<Skill, Integer> levels,
		Map<Skill, Integer> xp, int maxStep, ProgressionPlannerConfig.Strategy strategy, Random random, Kind kind)
	{
		List<Step> rebuilt = new ArrayList<>();
		for (String method : METHODS)
		{
			// Every skill of the plan starts at its level now (after the open goals): the queue always holds every
			// level from there to the plan's level
			Map<String, Integer> from = new LinkedHashMap<>();
			for (Map.Entry<String, String> entry : this.method.entrySet())
			{
				Skill skill = skill(entry.getKey());
				if (skill != null && method.equals(entry.getValue()) && target.containsKey(entry.getKey()))
				{
					from.put(entry.getKey(), levels.getOrDefault(skill, 1));
				}
			}
			rebuilt.addAll(steps(this, method, from, levels, xp, Math.max(0, maxStep), strategy, random, focusOrder,
				chance, kind));
		}
		queue = rebuilt;
		focus = mode;
	}

	/**
	 * Cuts the levels of one method's skills, from these levels to the plan's level, into steps of 1 up to maxStep
	 * levels (maxStep 0: the smart size, see smartSize). Which skill comes next follows the skill order: random,
	 * mostly low skills, or the lowest skill first. Never the same skill twice in a row while another skill is left.
	 * With checkpoint focus, the skills the first checkpoint not yet reached still needs come up more often (see
	 * refocus).
	 */
	private static List<Step> steps(Plan plan, String method, Map<String, Integer> from, Map<Skill, Integer> allLevels,
		Map<Skill, Integer> xpNow, int maxStep, ProgressionPlannerConfig.Strategy strategy, Random random,
		List<Focus> focusOrder, double chance, Kind kind)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Map.Entry<String, String> entry : plan.method.entrySet())
		{
			Skill skill = skill(entry.getKey());
			Integer start = from.get(entry.getKey());
			if (skill != null && start != null && method.equals(entry.getValue()))
			{
				levels.put(skill, start);
			}
		}
		// The XP every skill is at as the steps go: the start of its level, or further into it when known
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Integer> entry : levels.entrySet())
		{
			int start = Experience.getXpForLevel(entry.getValue());
			Integer now = xpNow == null ? null : xpNow.get(entry.getKey());
			xp.put(entry.getKey(), now != null && Experience.getLevelForXp(Math.max(0, now)) == entry.getValue()
				? Math.max(start, now) : start);
		}
		// Every skill's level as the steps go, for the checkpoints (skills of the other method stay where they are)
		Map<Skill, Integer> simulated = new EnumMap<>(Skill.class);
		simulated.putAll(allLevels);
		simulated.putAll(levels);
		boolean focusing = chance > 0 && focusOrder != null && !focusOrder.isEmpty();

		List<Step> steps = new ArrayList<>();
		Skill last = null;
		while (true)
		{
			List<Skill> open = new ArrayList<>();
			for (Map.Entry<Skill, Integer> entry : levels.entrySet())
			{
				if (entry.getValue() < plan.target.get(entry.getKey().name()))
				{
					open.add(entry.getKey());
				}
			}
			if (open.isEmpty())
			{
				return steps;
			}
			Focus focus = null;
			List<Skill> needed = new ArrayList<>();
			if (focusing)
			{
				for (Focus candidate : focusOrder)
				{
					for (Skill skill : open)
					{
						if (simulated.getOrDefault(skill, 1) < focusLevel(plan, candidate, skill))
						{
							needed.add(skill);
						}
					}
					if (!needed.isEmpty())
					{
						focus = candidate;
						break;
					}
				}
			}
			if (open.size() > 1 && last != null)
			{
				open.remove(last);
			}
			List<Skill> pool = open;
			if (focus != null)
			{
				List<Skill> focused = new ArrayList<>();
				List<Skill> others = new ArrayList<>();
				for (Skill skill : open)
				{
					(needed.contains(skill) ? focused : others).add(skill);
				}
				boolean toward = random.nextDouble() < chance;
				pool = toward ? focused : others;
				if (pool.isEmpty())
				{
					pool = toward ? others : focused;
				}
			}
			Skill skill = choose(pool, levels, last, strategy, random);
			int start = levels.get(skill);
			int wanted = plan.target.get(skill.name());
			int at = xp.get(skill);
			Step step;
			if (kind != null && kind.xpGoal(start, random))
			{
				// An XP goal: a round amount of XP; the last one ends exactly at the level wanted (it takes the rest
				// when what is left would be a tiny goal)
				int size = xpGoalSize(start, maxStep, random);
				int end = Experience.getXpForLevel(wanted);
				int stop = at + size < end - size / 4 ? at + size : end;
				step = new Step(skill.name(), start, Experience.getLevelForXp(stop), method);
				step.fromXp = at;
				step.toXp = stop;
			}
			else
			{
				int size;
				if (maxStep <= 0)
				{
					int[] range = smartRange(start);
					size = range[0] + random.nextInt(range[1] - range[0] + 1);
				}
				else
				{
					size = 1 + random.nextInt(maxStep);
				}
				step = new Step(skill.name(), start, Math.min(wanted, start + size), method);
			}
			if (focus != null && needed.contains(skill))
			{
				// Ends at the level the checkpoint needs, not past it
				int level = focusLevel(plan, focus, skill);
				if (step.xpGoal())
				{
					if (step.toXp > Experience.getXpForLevel(level))
					{
						step.toXp = Experience.getXpForLevel(level);
						step.to = level;
					}
				}
				else
				{
					step.to = Math.min(step.to, level);
				}
				step.checkpoint = focus.key;
			}
			steps.add(step);
			xp.put(skill, step.targetXp());
			levels.put(skill, step.to);
			simulated.put(skill, step.to);
			last = skill;
		}
	}

	/**
	 * The level a checkpoint needs of a skill, at most the plan's level for it; 0 when it needs none.
	 */
	private static int focusLevel(Plan plan, Focus focus, Skill skill)
	{
		Integer needed = focus.levels.get(skill);
		Integer wanted = plan.target.get(skill.name());
		return needed == null || wanted == null ? 0 : Math.min(needed, wanted);
	}

	/**
	 * The smallest and largest number of levels of a goal starting at this level, with the smart goal size; the plan
	 * picks a random size in between. Early levels take little XP, so goals are big there, and they get smaller as
	 * levels take longer: 15 to 29 levels at level 1, 4 to 7 at level 50, 1 to 3 at level 84 and 1 to 2 from level 90.
	 */
	static int[] smartRange(int level)
	{
		// About 22 levels at level 1, 5 at level 50 and 2 at level 85: a little smaller every level
		double size = 22 * Math.exp(-0.0285 * (level - 1));
		int low = Math.max(1, (int) Math.round(size * 0.7));
		int high = Math.max(low + (size >= 1.5 ? 1 : 0), (int) Math.round(size * 1.3));
		return new int[]{low, high};
	}

	private static Skill choose(List<Skill> pool, Map<Skill, Integer> levels, Skill last,
		ProgressionPlannerConfig.Strategy strategy, Random random)
	{
		switch (strategy == null ? ProgressionPlannerConfig.Strategy.RANDOM : strategy)
		{
			case LOW_WEIGHTED:
			{
				// Random, but a skill at half the level of another is four times as likely
				double[] weights = new double[pool.size()];
				double total = 0;
				for (int i = 0; i < pool.size(); i++)
				{
					int level = Math.max(1, levels.get(pool.get(i)));
					weights[i] = 1.0 / ((double) level * level);
					total += weights[i];
				}
				double roll = random.nextDouble() * total;
				for (int i = 0; i < pool.size(); i++)
				{
					roll -= weights[i];
					if (roll < 0)
					{
						return pool.get(i);
					}
				}
				return pool.get(pool.size() - 1);
			}
			case LOWEST_LEVEL:
			{
				int lowest = Integer.MAX_VALUE;
				for (Skill skill : pool)
				{
					lowest = Math.min(lowest, levels.get(skill));
				}
				List<Skill> lowestSkills = new ArrayList<>();
				for (Skill skill : pool)
				{
					if (levels.get(skill) == lowest)
					{
						lowestSkills.add(skill);
					}
				}
				return lowestSkills.get(random.nextInt(lowestSkills.size()));
			}
			default:
				return pool.get(random.nextInt(pool.size()));
		}
	}

	/**
	 * Takes the next step of a method out of the queue. Steps whose level you already have are dropped.
	 * Null when that method has nothing left.
	 */
	Step take(String wanted, Map<Skill, Integer> skillXp)
	{
		for (int i = 0; i < queue.size(); i++)
		{
			Step step = queue.get(i);
			if (!wanted.equals(step.method))
			{
				continue;
			}
			queue.remove(i);
			i--;
			Skill skill = step.skill();
			if (skill != null && skillXp.getOrDefault(skill, 0) < step.targetXp())
			{
				return step;
			}
		}
		return null;
	}

	/**
	 * Drops the steps still to come that are already reached (XP gained elsewhere, on mobile say), so they are not
	 * shown as upcoming goals. True when any was dropped.
	 */
	boolean dropReached(Map<Skill, Integer> skillXp)
	{
		return queue.removeIf(step ->
		{
			Skill skill = step.skill();
			Integer xp = skill == null ? null : skillXp.get(skill);
			return xp != null && xp >= step.targetXp();
		});
	}

	/**
	 * The steps still to come for a method, in order.
	 */
	List<Step> upcoming(String wanted)
	{
		List<Step> steps = new ArrayList<>();
		for (Step step : queue)
		{
			if (wanted.equals(step.method))
			{
				steps.add(step);
			}
		}
		return steps;
	}

	/**
	 * The place of a step like this one (same skill, levels and method) in the queue, or -1.
	 */
	int indexOf(Step wanted)
	{
		for (int i = 0; i < queue.size(); i++)
		{
			Step step = queue.get(i);
			if (step.skill.equals(wanted.skill) && step.from == wanted.from && step.to == wanted.to
				&& step.toXp == wanted.toXp && step.method.equals(wanted.method))
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * Moves a step of the queue to the place of another step of the same method (dragging an upcoming goal):
	 * dropped on a goal further down it comes after it, further up before it. The steps of every skill stay in
	 * level order, so a skill's later goals never come before its earlier ones.
	 */
	void move(int from, int to)
	{
		if (from == to || from < 0 || to < 0 || from >= queue.size() || to >= queue.size()
			|| !queue.get(from).method.equals(queue.get(to).method))
		{
			return;
		}
		queue.add(to, queue.remove(from));
		keepLevelOrder();
	}

	private void keepLevelOrder()
	{
		Map<String, List<Integer>> places = new LinkedHashMap<>();
		for (int i = 0; i < queue.size(); i++)
		{
			places.computeIfAbsent(queue.get(i).skill, skill -> new ArrayList<>()).add(i);
		}
		for (List<Integer> indexes : places.values())
		{
			List<Step> steps = new ArrayList<>();
			for (int index : indexes)
			{
				steps.add(queue.get(index));
			}
			steps.sort(Comparator.comparingInt(step -> step.from));
			for (int i = 0; i < indexes.size(); i++)
			{
				queue.set(indexes.get(i), steps.get(i));
			}
		}
	}

	/**
	 * A copy (with its own maps and queue), for the panel and for saving, so the client thread can go on changing
	 * this plan.
	 */
	Plan copy()
	{
		Plan copy = new Plan();
		copy.start.putAll(start);
		copy.target.putAll(target);
		copy.method.putAll(method);
		for (Step step : queue)
		{
			copy.queue.add(step.copy());
		}
		copy.createdAt = createdAt;
		copy.completedAt = completedAt;
		copy.name = name;
		copy.sources = new ArrayList<>(sources == null ? List.of() : sources);
		copy.finishedAt = new LinkedHashMap<>(finishedAt == null ? Map.of() : finishedAt);
		copy.focus = focus;
		return copy;
	}

	/**
	 * The name shown at the top of the Plan tab: the plan's own name, or "Custom plan" when it has none.
	 */
	String displayName()
	{
		return name == null || name.isBlank() ? "Custom plan" : name;
	}

	/**
	 * A skill's name as shown in the plugin. RuneLite calls Runecrafting "Runecraft".
	 */
	static String name(Skill skill)
	{
		return skill == Skill.RUNECRAFT ? "Runecrafting" : skill.getName();
	}

	boolean complete()
	{
		return completedAt > 0;
	}

	Map<Skill, Integer> targets()
	{
		Map<Skill, Integer> targets = new EnumMap<>(Skill.class);
		for (Map.Entry<String, Integer> entry : target.entrySet())
		{
			Skill skill = skill(entry.getKey());
			if (skill != null)
			{
				targets.put(skill, entry.getValue());
			}
		}
		return targets;
	}

	Map<Skill, String> methods()
	{
		Map<Skill, String> methods = new EnumMap<>(Skill.class);
		for (Map.Entry<String, String> entry : method.entrySet())
		{
			Skill skill = skill(entry.getKey());
			if (skill != null)
			{
				methods.put(skill, entry.getValue());
			}
		}
		return methods;
	}

	static int level(String skill, Map<Skill, Integer> skillXp)
	{
		Skill value = skill(skill);
		Integer xp = value == null ? null : skillXp.get(value);
		return xp == null ? 1 : Experience.getLevelForXp(xp);
	}

	static Skill skill(String name)
	{
		try
		{
			return Skill.valueOf(name);
		}
		catch (IllegalArgumentException | NullPointerException e)
		{
			return null;
		}
	}
}
