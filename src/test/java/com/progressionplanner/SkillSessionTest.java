package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests for the XP Tracker style XP per hour. Run them with: ./gradlew test
 */
public class SkillSessionTest
{
	private static final long PAUSE = 5 * 60_000L;
	private static final long TICK = 600;

	@Test
	public void firstXpIsTheStartAndEveryDropCounts()
	{
		SkillSession session = new SkillSession();
		long now = 1_000_000;
		session.onXp(1000, now);
		assertEquals(0, session.xpGained());
		assertTrue("no XP yet: paused", session.paused(now, PAUSE));

		session.onXp(1050, now);
		assertEquals(50, session.xpGained());
		assertEquals(1, session.actions());
		assertFalse(session.paused(now, PAUSE));
	}

	@Test
	public void timeCountsPerTickAndAtLeastOneMinute()
	{
		SkillSession session = new SkillSession();
		long now = 1_000_000;
		session.onXp(0, now);
		session.onXp(100, now);
		// Under a minute the XP Tracker divides by one minute
		assertEquals(6000.0, session.xpPerHour(), 0.001);

		// 200 ticks of 0.6 s = 2 minutes
		for (int i = 0; i < 200; i++)
		{
			now += TICK;
			session.tick(TICK, now, PAUSE);
			if (i % 10 == 0)
			{
				session.onXp(100 + (i / 10 + 1) * 50, now);
			}
		}
		assertEquals(120_000, session.timeMillis());
		assertEquals(session.xpGained() * 30.0, session.xpPerHour(), 0.001);
		assertEquals(21, session.actions());
	}

	@Test
	public void pausesAfterTheChosenTimeAndKeepsTheRate()
	{
		SkillSession session = new SkillSession();
		long now = 1_000_000;
		session.onXp(0, now);
		session.onXp(500, now);
		for (int i = 0; i < 1000; i++)
		{
			now += TICK;
			session.tick(TICK, now, PAUSE);
		}
		// 600 s ticked, but the pause came after 5 minutes: 300 s count
		assertTrue(session.paused(now, PAUSE));
		assertEquals(PAUSE, session.timeMillis(), TICK);
		double rate = session.xpPerHour();
		now += 3_600_000;
		session.tick(TICK, now, PAUSE);
		assertEquals(rate, session.xpPerHour(), 0.001);
	}

	@Test
	public void pauseResumeAndReset()
	{
		SkillSession session = new SkillSession();
		long now = 1_000_000;
		session.onXp(0, now);
		session.onXp(500, now);
		session.pause();
		session.tick(TICK, now + TICK, PAUSE);
		assertEquals(0, session.timeMillis());
		session.resume(now);
		session.tick(TICK, now + TICK, PAUSE);
		assertEquals(TICK, session.timeMillis());

		session.setLoggedOut(true);
		assertTrue(session.paused(now, PAUSE));

		session.reset();
		assertEquals(0, session.xpGained());
		assertEquals(0, session.actions());
		session.onXp(600, now);
		assertEquals(100, session.xpGained());
	}

	@Test
	public void actionsLeftUseTheAverageDrop()
	{
		SkillSession session = new SkillSession();
		session.onXp(0, 1);
		session.onXp(35, 1);
		session.onXp(70, 1);
		assertEquals(3, session.actionsLeft(100));
	}

	@Test
	public void countsGoOnAfterAStartAgain()
	{
		SkillSession session = new SkillSession();
		session.onXp(1000, 1);
		session.onXp(1500, 2);
		session.tick(600_000, 3, PAUSE);
		long[] saved = session.toSave();

		SkillSession again = SkillSession.restore(saved);
		assertEquals(500, again.xpGained());
		assertEquals(1, again.actions());
		assertEquals(600_000, again.timeMillis());
		// Paused until new XP, and XP gained elsewhere in between does not count: the first XP seen is the start
		assertTrue(again.paused(10, PAUSE));
		again.onXp(9000, 10);
		assertEquals(500, again.xpGained());
		again.onXp(9100, 11);
		assertEquals(600, again.xpGained());

		assertNull(SkillSession.restore(new long[]{-1, 0, 0}));
		assertNull(SkillSession.restore(new long[]{1}));
		assertNull(SkillSession.restore(null));
	}

	@Test
	public void xpWhileNotTrackedDoesNotCountLater()
	{
		SkillSession session = new SkillSession();
		session.onXp(1_000, 0);
		session.onXp(1_500, 1_000);
		assertEquals(500, session.xpGained());
		// Not a goal for a while: the XP is only followed
		session.follow(9_000);
		session.follow(12_000);
		assertEquals(500, session.xpGained());
		// A goal again: only what comes after counts
		session.onXp(12_100, 50_000);
		assertEquals(600, session.xpGained());
	}
}
