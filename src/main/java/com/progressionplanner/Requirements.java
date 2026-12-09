package com.progressionplanner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Quest;
import net.runelite.api.Skill;

/**
 * The levels you need for quests and achievement diaries (data in RequirementData), and which of them you still
 * have to do. Used by "Quests", "Diaries" and "Templates" in the New plan window: pick what you want to
 * do, and the levels it needs, also for the quests you must do first, become your goal.
 */
final class Requirements
{
	private static final Map<String, Item> BY_KEY = new LinkedHashMap<>();
	// By the name the game shows, in lower case: looked up while the quest list's right-click menu is built
	private static final Map<String, Item> BY_NAME = new HashMap<>();

	static
	{
		for (Item item : RequirementData.ITEMS)
		{
			BY_KEY.put(item.key, item);
			BY_NAME.putIfAbsent(item.name().toLowerCase(Locale.ROOT), item);
		}
	}

	private Requirements()
	{
	}

	enum Group
	{
		FREE("Free-to-play quests"),
		MEMBERS("Members quests"),
		MINIQUESTS("Miniquests"),
		DIARIES("Achievement diaries");

		final String title;

		Group(String title)
		{
			this.title = title;
		}
	}

	/**
	 * A required level, and whether it may be boosted.
	 */
	static final class Level
	{
		final int level;
		final boolean boostable;

		Level(int level, boolean boostable)
		{
			this.level = level;
			this.boostable = boostable;
		}
	}

	/**
	 * A quest, miniquest or achievement diary tier.
	 */
	static final class Item
	{
		// The RuneLite quest name for quests ("DRAGON_SLAYER_II"), the name for diaries
		final String key;
		final Quest quest;
		final String diaryName;
		final int varbit;
		final boolean members;
		final boolean miniquest;
		final Map<Skill, Level> skills;
		final Map<Skill, Level> ironSkills;
		// Quests to do first; those in startedOnly only have to be started
		final List<String> prereqs;
		final Set<String> startedOnly;
		// Combat level and quest points needed (0: none)
		final int combat;
		final int questPoints;

		private Item(String key, Quest quest, String diaryName, int varbit, boolean members, boolean miniquest,
			String skills, String iron, String prereqs, int combat, int questPoints)
		{
			this.key = key;
			this.quest = quest;
			this.diaryName = diaryName;
			this.varbit = varbit;
			this.members = members;
			this.miniquest = miniquest;
			this.skills = parse(skills);
			this.ironSkills = iron.isEmpty() ? this.skills : parse(iron);
			List<String> keys = new ArrayList<>();
			Set<String> started = new HashSet<>();
			for (String part : prereqs.isEmpty() ? new String[0] : prereqs.split(" "))
			{
				String prereq = part.endsWith("~") ? part.substring(0, part.length() - 1) : part;
				keys.add(prereq);
				if (part.endsWith("~"))
				{
					started.add(prereq);
				}
			}
			this.prereqs = List.copyOf(keys);
			this.startedOnly = Set.copyOf(started);
			this.combat = combat;
			this.questPoints = questPoints;
		}

		static Item quest(Quest quest, boolean members, boolean miniquest, String skills, String iron, String prereqs,
			int combat, int questPoints)
		{
			return new Item(quest.name(), quest, null, -1, members, miniquest, skills, iron, prereqs, combat,
				questPoints);
		}

		static Item diary(String name, int varbit, String skills, String iron, String prereqs, int combat,
			int questPoints)
		{
			return new Item(name, null, name, varbit, true, false, skills, iron, prereqs, combat, questPoints);
		}

		boolean isDiary()
		{
			return quest == null;
		}

		/**
		 * The part of the list it is in: free-to-play quests, members quests, miniquests or diaries.
		 */
		Group group()
		{
			if (isDiary())
			{
				return Group.DIARIES;
			}
			if (miniquest)
			{
				return Group.MINIQUESTS;
			}
			return members ? Group.MEMBERS : Group.FREE;
		}

		String name()
		{
			return isDiary() ? diaryName : quest.getName();
		}

		Map<Skill, Level> skills(boolean ironman)
		{
			return ironman ? ironSkills : skills;
		}

		/**
		 * "SKILL:level" with "b" for boostable, separated by spaces. Skills this RuneLite does not know are skipped.
		 */
		private static Map<Skill, Level> parse(String text)
		{
			Map<Skill, Level> levels = new EnumMap<>(Skill.class);
			if (text.isEmpty())
			{
				return levels;
			}
			for (String part : text.split(" "))
			{
				String[] pieces = part.split(":");
				boolean boostable = pieces[1].endsWith("b");
				int level = Integer.parseInt(boostable ? pieces[1].substring(0, pieces[1].length() - 1) : pieces[1]);
				try
				{
					levels.put(Skill.valueOf(pieces[0]), new Level(level, boostable));
				}
				catch (IllegalArgumentException e)
				{
					// A skill this RuneLite version does not have
				}
			}
			return levels;
		}
	}

	/**
	 * What the player has done, read on the client thread: finished and started quests, finished diaries, and
	 * whether the account is an ironman (some diaries need more levels then).
	 */
	static final class Progress
	{
		final Set<String> finished = new HashSet<>();
		final Set<String> started = new HashSet<>();
		boolean ironman;
		// Quest points, or -1 when not known
		int questPoints = -1;
	}

	static Collection<Item> all()
	{
		return Collections.unmodifiableCollection(BY_KEY.values());
	}

	/**
	 * Whether these quests or diaries need a level you do not have yet. False when you already have every level, so
	 * there is nothing to plan.
	 */
	static boolean needsLevels(Collection<Item> items, Progress progress, boolean boosts, Map<Skill, Integer> skillXp)
	{
		for (Map.Entry<Skill, Integer> level : levels(items, progress, boosts).entrySet())
		{
			Integer xp = skillXp.get(level.getKey());
			if (xp != null && level.getValue() > Experience.getLevelForXp(xp))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The quest or diary with this name as the game shows it ("Cook's Assistant", "Ardougne Easy Diary"), or null.
	 */
	static Item byName(String name)
	{
		return name == null ? null : BY_NAME.get(name.toLowerCase(Locale.ROOT));
	}

	static Item get(String key)
	{
		return BY_KEY.get(key);
	}

	/**
	 * The quests and diaries not finished yet, like the OSRS Wiki's lists: free-to-play quests and members quests in
	 * the order they came out, then the miniquests by name, then the diaries by area and tier.
	 */
	static List<Item> open(Progress progress)
	{
		List<Item> open = new ArrayList<>();
		for (Item item : BY_KEY.values())
		{
			if (!progress.finished.contains(item.key))
			{
				open.add(item);
			}
		}
		List<Item> diaryOrder = new ArrayList<>(BY_KEY.values());
		open.sort(Comparator.comparing(Item::group)
			.thenComparingInt(item -> item.group() == Group.DIARIES ? diaryOrder.indexOf(item) : release(item))
			.thenComparing(item -> sortName(item.name())));
		return open;
	}

	/**
	 * Place in the release order; quests missing from it (and miniquests) go last.
	 */
	private static int release(Item item)
	{
		int index = RequirementData.RELEASE_ORDER.indexOf(item.key);
		return index < 0 || item.miniquest ? Integer.MAX_VALUE : index;
	}

	/**
	 * Name for sorting by name: without "The " in front, ignoring case, like the wiki's miniquest list.
	 */
	private static String sortName(String name)
	{
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.startsWith("the ") ? lower.substring(4) : lower;
	}

	/**
	 * The level needed per skill for the chosen quests and diaries, including every quest that must be done (or
	 * started) first and is not done yet. With boosts, a boostable level is lowered by what a common boost gives.
	 */
	static Map<Skill, Integer> levels(Collection<Item> chosen, Progress progress, boolean boosts)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		Set<String> seen = new HashSet<>();
		List<Item> todo = new ArrayList<>(chosen);
		while (!todo.isEmpty())
		{
			Item item = todo.remove(todo.size() - 1);
			if (!seen.add(item.key))
			{
				continue;
			}
			for (Map.Entry<Skill, Level> entry : item.skills(progress.ironman).entrySet())
			{
				Level level = entry.getValue();
				int needed = boosts && level.boostable
					? Math.max(1, level.level - boost(entry.getKey(), level.level)) : level.level;
				levels.merge(entry.getKey(), needed, Math::max);
			}
			for (String key : item.prereqs)
			{
				Item prereq = BY_KEY.get(key);
				if (prereq != null && !done(item, key, progress))
				{
					todo.add(prereq);
				}
			}
		}
		return levels;
	}

	/**
	 * Whether a quest to do before an item is taken care of: finished, or started where starting it is enough.
	 */
	static boolean done(Item item, String prereq, Progress progress)
	{
		return progress.finished.contains(prereq)
			|| item.startedOnly.contains(prereq) && progress.started.contains(prereq);
	}

	/**
	 * What a common, cheap boost adds to a level (0 for skills without one). Only visible boosts, because quests and
	 * diaries do not count invisible ones.
	 */
	static int boost(Skill skill, int level)
	{
		switch (skill)
		{
			case ATTACK:
			case STRENGTH:
			case DEFENCE:
				// Super attack, strength and defence potions
				return 5 + level * 15 / 100;
			case RANGED:
				// Ranging potion
				return 4 + level / 10;
			case COOKING:
				// Chef's delight
				return 1 + level * 5 / 100;
			case AGILITY:
				// Summer pie
			case FISHING:
				// Admiral pie
			case SLAYER:
				// Wild pie
				return 5;
			case MAGIC:
				// Magic potion
			case CRAFTING:
				// Mushroom pie
			case FLETCHING:
				// Dragonfruit pie
			case HERBLORE:
				// Botanical pie
				return 4;
			case HUNTER:
				// Hunter potion
			case FARMING:
				// Garden pie
				return 3;
			case MINING:
			case SMITHING:
				// Dwarven stout
				return 1;
			default:
				return 0;
		}
	}
}
