package com.progressionplanner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/**
 * The quests and achievement diaries a plan was made for, and how close each one is: levels ready, skills left, a
 * quest (or combat level, or quest points) needed first, or done. Only levels, quests, combat level and quest points
 * are checked, not items. Has no Swing or RuneLite client code, so it can be tested on its own.
 */
final class Checkpoints
{
	// Shown at most under "Next checkpoints"
	static final int SHOWN = 3;

	private Checkpoints()
	{
	}

	enum Status
	{
		// Every level is there, and nothing has to be done first
		READY,
		// Every level is there, but a quest (or combat level, or quest points) is needed first
		DO_FIRST,
		// Levels still to train
		SKILLS_LEFT,
		DONE
	}

	/**
	 * One quest or diary of the plan.
	 */
	static final class Checkpoint
	{
		final Requirements.Item item;
		Status status;
		// "Herblore 5" per skill still short (levels to go), in skill order
		final List<String> skillsLeft = new ArrayList<>();
		// XP still needed for those levels, to put the closest first
		long xpLeft;
		// Names of what has to be done first: quests, "Combat level 85", "32 quest points"
		final List<String> first = new ArrayList<>();
		// Ready only thanks to a boost ("Count stat boosts")
		boolean withBoost;

		Checkpoint(Requirements.Item item)
		{
			this.item = item;
		}

		String name()
		{
			return item.name();
		}

		/**
		 * Short status text for the panel: "levels ready", "2 skills left", "blocked", "done".
		 */
		String statusText()
		{
			switch (status)
			{
				case READY:
					return withBoost ? "ready (boost)" : "levels ready";
				case DO_FIRST:
					return "blocked";
				case SKILLS_LEFT:
					return skillsLeft.size() + (skillsLeft.size() == 1 ? " skill left" : " skills left");
				default:
					return "done";
			}
		}

		/**
		 * Everything about it, for the tooltip.
		 */
		String details()
		{
			StringBuilder text = new StringBuilder(name()).append(": ");
			switch (status)
			{
				case READY:
					text.append(withBoost ? "every level is there with a boost" : "every level is there");
					break;
				case DO_FIRST:
					text.append("blocked: the levels are there, but first ").append(String.join(", ", first));
					break;
				case SKILLS_LEFT:
					text.append("still to train: ").append(String.join(", ", skillsLeft));
					if (!first.isEmpty())
					{
						text.append("; also ").append(String.join(", ", first));
					}
					break;
				default:
					text.append("done");
			}
			return text.toString();
		}
	}

	/**
	 * What the player has, to judge the checkpoints: levels (by XP), the quests and diaries done or started (null
	 * when not read yet: then nothing counts as done or as needed first), quest points (-1 when not known), boosts.
	 */
	static final class Player
	{
		Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
		Requirements.Progress progress;
		int questPoints = -1;
		boolean boosts;

		int level(Skill skill)
		{
			Integer xp = skillXp.get(skill);
			return xp == null ? 1 : Experience.getLevelForXp(Math.max(0, xp));
		}

		int combatLevel()
		{
			return Checkpoints.combatLevel(level(Skill.ATTACK), level(Skill.STRENGTH), level(Skill.DEFENCE), level(Skill.HITPOINTS),
				level(Skill.MAGIC), level(Skill.RANGED), level(Skill.PRAYER));
		}

		boolean ironman()
		{
			return progress != null && progress.ironman;
		}
	}

	/**
	 * The checkpoints of these quests and diaries (keys the plugin does not know are left out), in the plan's order,
	 * followed by every quest still to do before them: their prerequisites, and those of the prerequisites, as far
	 * back as it goes. Quests done (or started, where starting is enough) are not added. Until it is known which
	 * quests are done, only the plan's own quests and diaries are there.
	 */
	static List<Checkpoint> of(Collection<String> sources, Player player)
	{
		List<Checkpoint> checkpoints = new ArrayList<>();
		if (sources == null)
		{
			return checkpoints;
		}
		List<Requirements.Item> items = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (String key : sources)
		{
			Requirements.Item item = Requirements.get(key);
			if (item != null && seen.add(key))
			{
				items.add(item);
			}
		}
		if (player.progress != null)
		{
			// Breadth first: the nearest prerequisites come before the ones further back
			for (int i = 0; i < items.size(); i++)
			{
				Requirements.Item item = items.get(i);
				for (String key : item.prereqs)
				{
					Requirements.Item prereq = Requirements.get(key);
					boolean ok = player.progress.finished.contains(key)
						|| item.startedOnly.contains(key) && player.progress.started.contains(key);
					if (prereq != null && !ok && seen.add(key))
					{
						items.add(prereq);
					}
				}
			}
		}
		for (Requirements.Item item : items)
		{
			checkpoints.add(judge(item, player));
		}
		return checkpoints;
	}

	static Checkpoint judge(Requirements.Item item, Player player)
	{
		Checkpoint checkpoint = new Checkpoint(item);
		if (player.progress != null && player.progress.finished.contains(item.key))
		{
			checkpoint.status = Status.DONE;
			return checkpoint;
		}
		boolean levelsMet = true;
		for (Map.Entry<Skill, Requirements.Level> entry : item.skills(player.ironman()).entrySet())
		{
			Skill skill = entry.getKey();
			Requirements.Level needed = entry.getValue();
			int have = player.level(skill);
			if (have >= needed.level)
			{
				continue;
			}
			int boosted = neededLevel(skill, needed, player);
			if (have >= boosted)
			{
				checkpoint.withBoost = true;
				continue;
			}
			levelsMet = false;
			checkpoint.skillsLeft.add(Plan.name(skill) + " " + (boosted - have));
			Integer xp = player.skillXp.get(skill);
			checkpoint.xpLeft += Math.max(0, Experience.getXpForLevel(boosted) - (xp == null ? 0 : xp));
		}
		if (item.combat > 0 && player.combatLevel() < item.combat)
		{
			checkpoint.first.add("combat level " + item.combat);
		}
		if (item.questPoints > 0 && player.questPoints >= 0 && player.questPoints < item.questPoints)
		{
			checkpoint.first.add(item.questPoints + " quest points");
		}
		if (player.progress != null)
		{
			for (String key : item.prereqs)
			{
				Requirements.Item prereq = Requirements.get(key);
				boolean ok = player.progress.finished.contains(key)
					|| item.startedOnly.contains(key) && player.progress.started.contains(key);
				if (prereq != null && !ok)
				{
					checkpoint.first.add(prereq.name());
				}
			}
		}
		checkpoint.status = !levelsMet ? Status.SKILLS_LEFT : checkpoint.first.isEmpty() ? Status.READY
			: Status.DO_FIRST;
		return checkpoint;
	}

	/**
	 * The checkpoints still to reach, for checkpoint focus: each with the level it needs per skill (lowered by a
	 * boost where "Count stat boosts" allows it), in the order to train for them: every quest after the quests to
	 * do before it, otherwise in the plan's order. Checkpoints that need no level are left out.
	 */
	static List<Plan.Focus> focus(List<Checkpoint> all, Player player)
	{
		Map<String, Checkpoint> open = new java.util.LinkedHashMap<>();
		for (Checkpoint checkpoint : all)
		{
			if (checkpoint.status != Status.DONE)
			{
				open.put(checkpoint.item.key, checkpoint);
			}
		}
		List<Plan.Focus> order = new ArrayList<>();
		Set<String> visited = new HashSet<>();
		for (String key : open.keySet())
		{
			visit(key, open, visited, order, player);
		}
		return order;
	}

	private static void visit(String key, Map<String, Checkpoint> open, Set<String> visited, List<Plan.Focus> order,
		Player player)
	{
		Checkpoint checkpoint = open.get(key);
		if (checkpoint == null || !visited.add(key))
		{
			return;
		}
		for (String prereq : checkpoint.item.prereqs)
		{
			visit(prereq, open, visited, order, player);
		}
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		for (Map.Entry<Skill, Requirements.Level> entry : checkpoint.item.skills(player.ironman()).entrySet())
		{
			levels.put(entry.getKey(), neededLevel(entry.getKey(), entry.getValue(), player));
		}
		if (!levels.isEmpty())
		{
			order.add(new Plan.Focus(key, levels));
		}
	}

	/**
	 * The level that counts for a requirement: lower by a common boost when boosts count and the level may be boosted.
	 */
	static int neededLevel(Skill skill, Requirements.Level needed, Player player)
	{
		return player.boosts && needed.boostable
			? Math.max(1, needed.level - Requirements.boost(skill, needed.level)) : needed.level;
	}

	/**
	 * The next checkpoints to show: not done, levels ready first, then those that need something first, then the
	 * ones with the least XP left. At most "most".
	 */
	static List<Checkpoint> next(List<Checkpoint> all, int most)
	{
		List<Checkpoint> open = new ArrayList<>();
		for (Checkpoint checkpoint : all)
		{
			if (checkpoint.status != Status.DONE)
			{
				open.add(checkpoint);
			}
		}
		open.sort(Comparator.comparingInt((Checkpoint checkpoint) -> checkpoint.status.ordinal())
			.thenComparingLong(checkpoint -> checkpoint.xpLeft));
		return open.size() > most ? new ArrayList<>(open.subList(0, most)) : open;
	}

	/**
	 * How many have every level (ready, needed first, or done).
	 */
	static int levelsReady(List<Checkpoint> all)
	{
		int ready = 0;
		for (Checkpoint checkpoint : all)
		{
			if (checkpoint.status != Status.SKILLS_LEFT)
			{
				ready++;
			}
		}
		return ready;
	}

	/**
	 * The keys whose levels are all there now (for the "Levels ready" pop-up: it shows when one is added).
	 */
	static List<String> levelsMet(List<Checkpoint> all)
	{
		List<String> keys = new ArrayList<>();
		for (Checkpoint checkpoint : all)
		{
			if (checkpoint.status == Status.READY || checkpoint.status == Status.DO_FIRST)
			{
				keys.add(checkpoint.item.key);
			}
		}
		return keys;
	}

	/**
	 * The quests and diaries a goal of this skill helps toward: those still needing a level of the skill above
	 * where the goal starts.
	 */
	static List<String> countsToward(List<Checkpoint> all, Skill skill, int fromLevel, boolean ironman)
	{
		List<String> names = new ArrayList<>();
		for (Checkpoint checkpoint : all)
		{
			if (checkpoint.status == Status.DONE)
			{
				continue;
			}
			Requirements.Level needed = checkpoint.item.skills(ironman).get(skill);
			if (needed != null && needed.level > fromLevel)
			{
				names.add(checkpoint.name());
			}
		}
		return names;
	}

	/**
	 * The combat level, like the game works it out.
	 */
	static int combatLevel(int attack, int strength, int defence, int hitpoints, int magic, int ranged, int prayer)
	{
		double base = 0.25 * (defence + hitpoints + Math.floor(prayer / 2.0));
		double melee = 0.325 * (attack + strength);
		double range = 0.325 * Math.floor(ranged * 1.5);
		double mage = 0.325 * Math.floor(magic * 1.5);
		return (int) Math.floor(base + Math.max(melee, Math.max(range, mage)));
	}
}
