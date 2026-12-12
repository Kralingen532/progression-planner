package com.progressionplanner;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Your usual XP per hour in every skill, remembered between sessions, for the time estimates of upcoming goals and of
 * the whole plan. It adds up the XP gained and the time trained (only time the skill's tracker ran, not paused
 * time). Once a skill has more than 10 hours, both totals are scaled down to 10 hours, keeping the rate: older
 * training weighs less and less without being dropped at once, so the rate follows when you switch to a faster
 * method.
 */
final class RateMemory
{
	// The totals are kept at (at most) ten hours of training
	static final long WINDOW_MILLIS = 10 * 3_600_000L;
	// Less than ten minutes of training says too little
	static final long MIN_MILLIS = 10 * 60_000L;

	private final Map<Skill, long[]> totals = new EnumMap<>(Skill.class);
	private boolean dirty;

	synchronized void add(Skill skill, long xp, long millis)
	{
		if (xp <= 0 && millis <= 0)
		{
			return;
		}
		long[] total = totals.computeIfAbsent(skill, s -> new long[2]);
		total[0] += Math.max(0, xp);
		total[1] += Math.max(0, millis);
		if (total[1] > WINDOW_MILLIS)
		{
			// Keep the rate, forget the oldest part
			double keep = WINDOW_MILLIS / (double) total[1];
			total[0] = Math.round(total[0] * keep);
			total[1] = WINDOW_MILLIS;
		}
		dirty = true;
	}

	/**
	 * Remembered XP per hour, or 0 when the skill was not trained long enough yet.
	 */
	synchronized double xpPerHour(Skill skill)
	{
		long[] total = totals.get(skill);
		if (total == null || total[1] < MIN_MILLIS || total[0] <= 0)
		{
			return 0;
		}
		return total[0] * 3_600_000.0 / total[1];
	}

	synchronized boolean takeDirty()
	{
		boolean was = dirty;
		dirty = false;
		return was;
	}

	synchronized Map<String, long[]> toSave()
	{
		Map<String, long[]> save = new LinkedHashMap<>();
		totals.forEach((skill, total) -> save.put(skill.name(), total.clone()));
		return save;
	}

	synchronized void load(Map<String, long[]> saved)
	{
		totals.clear();
		dirty = false;
		if (saved == null)
		{
			return;
		}
		saved.forEach((name, total) ->
		{
			try
			{
				// Negative numbers can only come from a damaged save
				if (total != null && total.length == 2 && total[0] >= 0 && total[1] >= 0)
				{
					totals.put(Skill.valueOf(name), total.clone());
				}
			}
			catch (IllegalArgumentException e)
			{
				// A skill this RuneLite does not have
			}
		});
	}
}
