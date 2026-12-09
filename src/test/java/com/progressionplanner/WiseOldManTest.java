package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.List;
import org.junit.Test;

/**
 * Tests for reading Wise Old Man's answers (the WOM tab).
 */
public class WiseOldManTest
{
	private static JsonElement json(String text)
	{
		return new Gson().fromJson(text, JsonElement.class);
	}

	@Test
	public void aTimelineIsReadOldestFirstAndBadPointsAreSkipped()
	{
		List<WiseOldMan.Point> points = WiseOldMan.readTimeline(json("["
			+ "{\"value\": 2000, \"date\": \"2026-12-02T10:00:00.000Z\"},"
			+ "{\"value\": 1000, \"date\": \"2026-12-01T10:00:00.000Z\"},"
			+ "{\"value\": 1500, \"date\": \"not a date\"},"
			+ "{\"value\": -1, \"date\": \"2026-12-03T10:00:00.000Z\"},"
			+ "\"junk\"]"));

		assertEquals(2, points.size());
		assertEquals(1000, points.get(0).xp);
		assertEquals(2000, points.get(1).xp);
	}

	@Test
	public void somethingElseThanATimelineGivesNoPoints()
	{
		assertTrue(WiseOldMan.readTimeline(json("{\"message\": \"error\"}")).isEmpty());
		assertTrue(WiseOldMan.readTimeline(null).isEmpty());
	}

	@Test
	public void gainedXpIsReadFromOverall()
	{
		WiseOldMan.Gain gain = WiseOldMan.readGain("week", json(
			"{\"data\": {\"skills\": {\"overall\": {\"experience\": {\"gained\": 123456}}}}}"));

		assertEquals("week", gain.period);
		assertEquals(123456, gain.xp);
	}

	@Test
	public void aMissingOrNegativeGainIsZero()
	{
		assertEquals(0, WiseOldMan.readGain("day", json("{}")).xp);
		assertEquals(0, WiseOldMan.readGain("day", json(
			"{\"data\": {\"skills\": {\"overall\": {\"experience\": {\"gained\": -5}}}}}")).xp);
	}

	@Test
	public void chartPeriodsBeyondWiseOldMansOwnUseDates()
	{
		java.time.Instant now = java.time.Instant.parse("2026-12-09T12:00:00Z");
		org.junit.Assert.assertEquals("&period=week", WiseOldMan.timeRange("week", now));
		org.junit.Assert.assertEquals("&startDate=2026-09-09T12%3A00%3A00Z&endDate=2026-12-09T12%3A00%3A00Z",
			WiseOldMan.timeRange(WiseOldMan.THREE_MONTHS, now));
		org.junit.Assert.assertEquals("&startDate=2026-11-24T12%3A00%3A00Z&endDate=2026-12-09T12%3A00%3A00Z",
			WiseOldMan.timeRange("days:15", now));
		// Out of range or unreadable: kept within 1 to 3650 days, or 90
		org.junit.Assert.assertEquals(1, WiseOldMan.customDays("days:0"));
		org.junit.Assert.assertEquals(3650, WiseOldMan.customDays("days:99999"));
		org.junit.Assert.assertEquals(90, WiseOldMan.customDays("days:x"));
		org.junit.Assert.assertEquals("Last 15 days", WomView.periodName("days:15"));
		org.junit.Assert.assertEquals("3 months", WomView.periodName(WiseOldMan.THREE_MONTHS));
		org.junit.Assert.assertEquals(WiseOldMan.THREE_MONTHS, WomView.periodKey("3 months", "week"));
		org.junit.Assert.assertEquals("year", WomView.periodKey("Year", "week"));
	}
}
