package com.progressionplanner;

/**
 * XP tracking for one skill, on its own (apart from RuneLite's XP Tracker, so Reset /hr here resets only this one) but
 * the same way: the first XP seen after logging in is the start, every XP drop after that is counted (with one action
 * per drop), and the time counts per game tick while the skill is not paused. A skill pauses after the chosen minutes without XP, when you pause it by hand, or (with
 * "Pause on logout") while logged out. XP per hour is the XP gained divided by the time, where the time is at least
 * one minute, like the XP Tracker does, so the first drops do not give a silly rate. Unlike the XP Tracker the counts
 * are kept per account between sessions (see toSave), so they go on after RuneLite is started again.
 */
final class SkillSession
{
	private int lastXp = -1;
	private long xpGained;
	private int actions;
	private long timeMillis;
	private long lastChangeMillis;
	private boolean pausedByHand;
	private boolean loggedOut;

	/**
	 * New XP for the skill at time now.
	 */
	synchronized void onXp(int xp, long now)
	{
		if (lastXp < 0)
		{
			lastXp = xp;
			return;
		}
		int delta = xp - lastXp;
		lastXp = xp;
		if (delta > 0)
		{
			xpGained += delta;
			actions++;
			lastChangeMillis = now;
			pausedByHand = false;
			loggedOut = false;
		}
	}

	/**
	 * The skill's XP while it is not tracked (no goal for it): only remembered, so nothing gained meanwhile counts
	 * once it is tracked again. No XP gained, no action, no time.
	 */
	synchronized void follow(int xp)
	{
		lastXp = xp;
	}

	/**
	 * One game tick, deltaMillis after the previous one. Time only counts while the skill is not paused.
	 */
	synchronized void tick(long deltaMillis, long now, long pauseMillis)
	{
		if (!paused(now, pauseMillis))
		{
			timeMillis += deltaMillis;
		}
	}

	synchronized boolean paused(long now, long pauseMillis)
	{
		return pausedByHand || loggedOut || lastChangeMillis == 0 || now - lastChangeMillis > pauseMillis;
	}

	synchronized void pause()
	{
		pausedByHand = true;
	}

	/**
	 * Starts the clock again by hand, as if XP was just gained.
	 */
	synchronized void resume(long now)
	{
		pausedByHand = false;
		loggedOut = false;
		lastChangeMillis = now;
	}

	synchronized void setLoggedOut(boolean loggedOut)
	{
		this.loggedOut = loggedOut;
	}

	/**
	 * Like the XP Tracker's reset: XP, actions and time start over from the XP you have now.
	 */
	synchronized void reset()
	{
		xpGained = 0;
		actions = 0;
		timeMillis = 0;
	}

	synchronized long xpGained()
	{
		return xpGained;
	}

	synchronized int actions()
	{
		return actions;
	}

	synchronized long timeMillis()
	{
		return timeMillis;
	}

	private synchronized double hours()
	{
		// At least a minute, like the XP Tracker, so the first XP drop does not give a huge rate
		return Math.max(60, timeMillis / 1000) / 3600.0;
	}

	synchronized double xpPerHour()
	{
		return xpGained <= 0 ? 0 : xpGained / hours();
	}

	/**
	 * Actions done: one per XP drop.
	 */
	synchronized int actionsDone()
	{
		return actions;
	}

	synchronized double actionsPerHour()
	{
		return actions <= 0 ? 0 : actions / hours();
	}

	/**
	 * Actions still needed for remainingXp at the average XP per action so far, or -1 when not known.
	 */
	synchronized long actionsLeft(long remainingXp)
	{
		if (actions <= 0 || xpGained <= 0)
		{
			return -1;
		}
		return (long) Math.ceil(remainingXp / (xpGained / (double) actions));
	}

	synchronized long lastChangeMillis()
	{
		return lastChangeMillis;
	}

	/**
	 * What is kept between sessions: XP gained, actions and time. The rest starts fresh: the first XP seen after
	 * logging in is the new start (XP gained elsewhere in between does not count), and the skill is paused until then.
	 */
	synchronized long[] toSave()
	{
		return new long[]{xpGained, actions, timeMillis};
	}

	/**
	 * A session that goes on from saved counts; null when they make no sense.
	 */
	static SkillSession restore(long[] saved)
	{
		if (saved == null || saved.length < 3 || saved[0] < 0 || saved[1] < 0 || saved[2] < 0
			|| saved[0] > 200_000_000L || saved[1] > Integer.MAX_VALUE)
		{
			return null;
		}
		SkillSession session = new SkillSession();
		session.xpGained = saved[0];
		session.actions = (int) saved[1];
		session.timeMillis = saved[2];
		return session;
	}

	/**
	 * A copy with the numbers of this moment, for the panel: it then shows what was counted at the last game tick,
	 * not numbers that change while it is being drawn.
	 */
	synchronized SkillSession copy()
	{
		SkillSession copy = new SkillSession();
		copy.lastXp = lastXp;
		copy.xpGained = xpGained;
		copy.actions = actions;
		copy.timeMillis = timeMillis;
		copy.lastChangeMillis = lastChangeMillis;
		copy.pausedByHand = pausedByHand;
		copy.loggedOut = loggedOut;
		return copy;
	}
}
