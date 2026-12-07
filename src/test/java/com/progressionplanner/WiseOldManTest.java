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
}
