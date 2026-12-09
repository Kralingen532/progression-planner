package com.progressionplanner;

/**
 * A plan that is over, for the History tab: its name, when it ran, whether every goal of it was reached, and what
 * was reached in it. Saved as JSON per account. The goals themselves stay in the goal history (as long as it keeps
 * them); the numbers here are kept even when old goals are trimmed from it.
 */
final class PlanRecord
{
	// Ended with every goal reached; otherwise it was replaced by a new plan or cleared
	static final String COMPLETED = "COMPLETED";
	static final String REPLACED = "REPLACED";
	static final String CLEARED = "CLEARED";

	String name;
	long startedAt;
	long endedAt;
	String outcome;
	int goals;
	int levels;

	PlanRecord()
	{
	}

	PlanRecord(String name, long startedAt, long endedAt, String outcome, int goals, int levels)
	{
		this.name = name;
		this.startedAt = startedAt;
		this.endedAt = endedAt;
		this.outcome = outcome;
		this.goals = goals;
		this.levels = levels;
	}

	PlanRecord copy()
	{
		return new PlanRecord(name, startedAt, endedAt, outcome, goals, levels);
	}

	boolean completed()
	{
		return COMPLETED.equals(outcome);
	}

	/**
	 * The name shown: the plan's own name, or "Custom plan".
	 */
	String displayName()
	{
		return name == null || name.isBlank() ? "Custom plan" : name;
	}

	/**
	 * Whether a goal reached at this time belongs to this plan.
	 */
	boolean contains(long time)
	{
		return time >= startedAt && time <= endedAt;
	}
}
