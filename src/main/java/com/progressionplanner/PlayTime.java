package com.progressionplanner;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * How long you train per day, for the "Finish date": the time a skill's tracker ran (not paused), per
 * calendar day, kept for the last 14 days. The average counts whole days only (not today), and days you did not play
 * count as 0, so it follows how often you really play. Known after 3 whole days. Pure Java, so it can be tested
 * without RuneLite.
 */
final class PlayTime
{
	// The days the average is taken over, at most
	static final int WINDOW_DAYS = 14;
	// Whole days needed before there is an average
	static final int MIN_DAYS = 3;
	private static final String SINCE = "since";

	// Day (days since 1970-01-01) to milliseconds trained that day
	private final TreeMap<Long, Long> days = new TreeMap<>();
	// The first day measured; -1 before anything was measured
	private long since = -1;
	private boolean dirty;

	/**
	 * Adds time trained on a day.
	 */
	synchronized void add(long day, long millis)
	{
		if (millis <= 0)
		{
			return;
		}
		if (since < 0 || day < since)
		{
			since = day;
		}
		days.merge(day, millis, Long::sum);
		days.headMap(day - WINDOW_DAYS, true).clear();
		dirty = true;
	}

	/**
	 * Whole days measured so far, before today (at most WINDOW_DAYS).
	 */
	synchronized int wholeDays(long today)
	{
		return since < 0 ? 0 : (int) Math.max(0, Math.min(WINDOW_DAYS, today - since));
	}

	/**
	 * The average hours trained per day over the whole days measured (up to the last 14, not today); -1 when fewer
	 * than 3 whole days were measured.
	 */
	synchronized double hoursPerDay(long today)
	{
		int count = wholeDays(today);
		if (count < MIN_DAYS)
		{
			return -1;
		}
		long total = 0;
		for (Map.Entry<Long, Long> entry : days.subMap(today - count, true, today, false).entrySet())
		{
			total += entry.getValue();
		}
		return total / 3_600_000.0 / count;
	}

	/**
	 * The days to go for this many hours of training at the average pace, rounded up; -1 when not known (no average
	 * yet, or no training at all in the days measured).
	 */
	synchronized long daysFor(double hours, long today)
	{
		double perDay = hoursPerDay(today);
		if (perDay <= 0 || hours <= 0)
		{
			return -1;
		}
		return (long) Math.ceil(hours / perDay);
	}

	/**
	 * What is saved: "since" and every day measured, as day numbers to milliseconds.
	 */
	synchronized Map<String, Long> toSave()
	{
		Map<String, Long> save = new LinkedHashMap<>();
		if (since >= 0)
		{
			save.put(SINCE, since);
		}
		days.forEach((day, millis) -> save.put(String.valueOf(day), millis));
		return save;
	}

	/**
	 * Loads what was saved (null or broken entries: nothing).
	 */
	synchronized void load(Map<String, Long> saved)
	{
		days.clear();
		since = -1;
		dirty = false;
		if (saved == null)
		{
			return;
		}
		saved.forEach((key, value) ->
		{
			if (value == null)
			{
				return;
			}
			if (SINCE.equals(key))
			{
				since = Math.max(-1, value);
				return;
			}
			try
			{
				long day = Long.parseLong(key);
				if (value > 0 && value <= 86_400_000L)
				{
					days.put(day, value);
				}
			}
			catch (NumberFormatException ignored)
			{
				// Not a day: left out
			}
		});
		if (since < 0 && !days.isEmpty())
		{
			since = days.firstKey();
		}
	}

	/**
	 * Whether something changed since the last save (and clears it).
	 */
	synchronized boolean takeDirty()
	{
		boolean was = dirty;
		dirty = false;
		return was;
	}
}
