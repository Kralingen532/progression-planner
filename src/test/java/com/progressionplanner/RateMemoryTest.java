package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for the remembered XP per hour.
 */
public class RateMemoryTest
{
	private static final long HOUR = 3_600_000L;

	@Test
	public void rateIsXpPerHourOfTrainingTime()
	{
		RateMemory memory = new RateMemory();
		memory.add(Skill.MINING, 30_000, HOUR);
		assertEquals(30_000, memory.xpPerHour(Skill.MINING), 0.1);
	}

	@Test
	public void tooLittleTrainingGivesNoRate()
	{
		RateMemory memory = new RateMemory();
		memory.add(Skill.MINING, 5_000, 5 * 60_000L);
		assertEquals(0, memory.xpPerHour(Skill.MINING), 0.1);
	}

	@Test
	public void onlyTheLastTenHoursCount()
	{
		RateMemory memory = new RateMemory();
		memory.add(Skill.MINING, 200_000, 10 * HOUR);
		// Ten hours at 60k/hr after ten hours at 20k/hr: the rate moves most of the way to 60k
		for (int i = 0; i < 10; i++)
		{
			memory.add(Skill.MINING, 60_000, HOUR);
		}
		assertTrue(memory.xpPerHour(Skill.MINING) > 40_000);
	}

	@Test
	public void savedRatesComeBack()
	{
		RateMemory memory = new RateMemory();
		memory.add(Skill.FISHING, 20_000, HOUR);
		RateMemory loaded = new RateMemory();
		loaded.load(memory.toSave());
		assertEquals(20_000, loaded.xpPerHour(Skill.FISHING), 0.1);
		assertEquals(0, loaded.xpPerHour(Skill.MINING), 0.1);
	}
}
