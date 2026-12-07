package com.progressionplanner;

import java.util.UUID;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/**
 * One small goal of the plan: train a skill from one level to another, e.g. "Thieving 1 -> 2".
 *
 * Saved as JSON, so never rename fields or enum values: saved goals would lose them. Goals of older versions with
 * another type or status are read as null and dropped when loaded.
 */
public class Goal
{
	public enum Type
	{
		SKILL
	}

	public enum Status
	{
		CURRENT,
		COMPLETED
	}

	public String id = UUID.randomUUID().toString();
	public Type type = Type.SKILL;
	public Status status;
	public String title;
	public long createdAt;
	public long completedAt;
	// Kept in sync with status == COMPLETED
	public boolean completed;

	public Skill skill;
	public int startXp;
	public int targetXp;
	public int currentXp;
	// How you train it: "ACTIVE" or "AFK" (Plan.ACTIVE, Plan.AFK)
	public String method;

	/**
	 * A copy for the panel and the overlay, so they never read a goal while the client thread changes it.
	 */
	Goal copy()
	{
		Goal copy = new Goal();
		copy.id = id;
		copy.type = type;
		copy.status = status;
		copy.title = title;
		copy.createdAt = createdAt;
		copy.completedAt = completedAt;
		copy.completed = completed;
		copy.skill = skill;
		copy.startXp = startXp;
		copy.targetXp = targetXp;
		copy.currentXp = currentXp;
		copy.method = method;
		return copy;
	}

	boolean isOpen()
	{
		return status == Status.CURRENT;
	}

	/**
	 * The goal's name: "Thieving 1 -> 2". Plain text; the panel replaces the arrow with a real one.
	 */
	String describe()
	{
		if (skill == null)
		{
			return title == null ? "" : title;
		}
		return Plan.name(skill) + " " + Experience.getLevelForXp(startXp) + " -> " + Experience.getLevelForXp(targetXp);
	}

	/**
	 * Progress from 0 to 1, from the start of the level the goal began at (level 1 = 0 XP), like the XP Tracker's bar.
	 */
	double progress()
	{
		if (status == Status.COMPLETED)
		{
			return 1;
		}
		int base = levelStartXp();
		int range = targetXp - base;
		double value = range <= 0 ? 1 : (currentXp - base) / (double) range;
		return Math.max(0, Math.min(1, value));
	}

	/**
	 * XP at the start of the level this goal began at, e.g. 0 for level 1 and 83 for level 2.
	 */
	int levelStartXp()
	{
		return Experience.getXpForLevel(Experience.getLevelForXp(startXp));
	}

	/**
	 * XP still to go.
	 */
	long remaining()
	{
		return Math.max(0, targetXp - currentXp);
	}

	/**
	 * XP gained since the goal started.
	 */
	long achieved()
	{
		return Math.max(0, currentXp - startXp);
	}
}
