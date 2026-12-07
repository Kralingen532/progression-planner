package com.progressionplanner;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Tests for how the Plan tab writes the time left.
 */
public class GoalsViewTest
{
	@Test
	public void durationIsWrittenInMinutesHoursAndDays()
	{
		assertEquals("45 min", GoalsView.duration(0.75));
		assertEquals("3 hours 20 min", GoalsView.duration(3 + 1 / 3.0));
		assertEquals("17 hours", GoalsView.duration(17));
		assertEquals("1 day", GoalsView.duration(24));
		assertEquals("3 days 4 hours", GoalsView.duration(76));
		assertEquals("415 days 2 hours", GoalsView.duration(9962));
	}
}
