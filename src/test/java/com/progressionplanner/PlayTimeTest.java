package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.Map;
import org.junit.Test;

public class PlayTimeTest
{
	private static final long HOUR = 3_600_000L;
	private static final long TODAY = 20_000;

	@Test
	public void knownAfterThreeWholeDays()
	{
		PlayTime time = new PlayTime();
		time.add(TODAY - 2, 2 * HOUR);
		time.add(TODAY - 1, HOUR);
		assertEquals(-1, time.hoursPerDay(TODAY), 0);
		assertEquals(2, time.wholeDays(TODAY));
		time.add(TODAY - 3, 3 * HOUR);
		// 3 + 2 + 1 hours over 3 whole days; today does not count yet
		time.add(TODAY, 10 * HOUR);
		assertEquals(2.0, time.hoursPerDay(TODAY), 0.0001);
	}

	@Test
	public void daysWithoutPlayCountAsNothing()
	{
		PlayTime time = new PlayTime();
		time.add(TODAY - 4, 4 * HOUR);
		// Nothing on the 3 days after it
		assertEquals(1.0, time.hoursPerDay(TODAY), 0.0001);
		// 10 hours to go at 1 hour a day: 10 days
		assertEquals(10, time.daysFor(10, TODAY));
	}

	@Test
	public void onlyTheLastFourteenDaysCount()
	{
		PlayTime time = new PlayTime();
		time.add(TODAY - 30, 20 * HOUR);
		for (long day = TODAY - 14; day < TODAY; day++)
		{
			time.add(day, HOUR);
		}
		assertEquals(14, time.wholeDays(TODAY));
		assertEquals(1.0, time.hoursPerDay(TODAY), 0.0001);
	}

	@Test
	public void savesAndLoads()
	{
		PlayTime time = new PlayTime();
		time.add(TODAY - 5, HOUR);
		time.add(TODAY - 1, 2 * HOUR);
		assertTrue(time.takeDirty());
		Map<String, Long> saved = time.toSave();
		saved.put("nonsense", 5L);
		PlayTime back = new PlayTime();
		back.load(saved);
		assertEquals(time.hoursPerDay(TODAY), back.hoursPerDay(TODAY), 0.0001);
		assertEquals(5, back.wholeDays(TODAY));
		back.load(null);
		assertEquals(-1, back.hoursPerDay(TODAY), 0);
	}

	@Test
	public void theEstimatedDateUsesTheAverage()
	{
		PanelData data = new PanelData();
		data.today = java.time.LocalDate.of(2026, 12, 19).toEpochDay();
		data.hoursPerDay = 2;
		data.playDays = 5;
		// 7 hours at 2 hours a day: 4 days
		assertEquals(Ui.date(java.time.LocalDate.of(2026, 12, 23)), GoalsView.estimatedDone(data, 7));
		data.hoursPerDay = -1;
		data.playDays = 1;
		assertEquals("known in 2 days", GoalsView.estimatedDone(data, 7));
		data.playDays = 2;
		assertEquals("known in 1 day", GoalsView.estimatedDone(data, 7));
		data.hoursPerDay = 0;
		assertEquals("not known yet", GoalsView.estimatedDone(data, 7));
	}
}
