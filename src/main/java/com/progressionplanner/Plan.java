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

		Step copy()
		{
			return new Step(skill, from, to, method);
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

	/**
	 * A plan for the chosen skills: level wanted and training method per skill. Skills already at (or above) the
	 * level are left out. Null when nothing is left.
	 */
	static Plan of(Map<Skill, Integer> targets, Map<Skill, String> methods, Map<Skill, Integer> skillXp, int maxStep,
		ProgressionPlannerConfig.Strategy strategy, Random random, long now)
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
		for (String method : METHODS)
		{
			plan.queue.addAll(steps(plan, method, Math.max(0, maxStep), strategy, random));
		}
		plan.createdAt = now;
		return plan;
	}

	/**
	 * Cuts the levels of one method's skills into steps of 1 up to maxStep levels (maxStep 0: the smart size, see
	 * smartSize). Which skill comes next follows
	 * the skill order: random, mostly low skills, or the lowest skill first. Never the same skill twice in
	 * a row while another skill is left.
	 */
	private static List<Step> steps(Plan plan, String method, int maxStep, ProgressionPlannerConfig.Strategy strategy,
		Random random)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Map.Entry<String, String> entry : plan.method.entrySet())
		{
			Skill skill = skill(entry.getKey());
			if (skill != null && method.equals(entry.getValue()))
			{
				levels.put(skill, plan.start.get(entry.getKey()));
			}
		}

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
			if (open.size() > 1 && last != null)
			{
				open.remove(last);
			}
			Skill skill = choose(open, levels, last, strategy, random);
			int from = levels.get(skill);
			int size;
			if (maxStep <= 0)
			{
				int[] range = smartRange(from);
				size = range[0] + random.nextInt(range[1] - range[0] + 1);
			}
			else
			{
				size = 1 + random.nextInt(maxStep);
			}
			int to = Math.min(plan.target.get(skill.name()), from + size);
			steps.add(new Step(skill.name(), from, to, method));
			levels.put(skill, to);
			last = skill;
		}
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
			if (step.skill() != null && level(step.skill, skillXp) < step.to)
			{
				return step;
			}
		}
		return null;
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
				&& step.method.equals(wanted.method))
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
