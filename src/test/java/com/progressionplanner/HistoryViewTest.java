package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.UUID;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;

/**
 * Tests for how the History tab puts goals with plans.
 */
public class HistoryViewTest
{
	private static final long DAY = 86_400_000L;

	private static Goal reached(Skill skill, int from, int to, long at)
	{
		Goal goal = new Goal();
		goal.id = UUID.randomUUID().toString();
		goal.type = Goal.Type.SKILL;
		goal.skill = skill;
		goal.startXp = Experience.getXpForLevel(from);
		goal.targetXp = Experience.getXpForLevel(to);
		goal.currentXp = goal.targetXp;
		goal.status = Goal.Status.COMPLETED;
		goal.completed = true;
		goal.completedAt = at;
		return goal;
	}

	@Test
	public void goalsGoWithThePlanTheyWereReachedIn()
	{
		long now = 1_000 * DAY;
		PanelData data = new PanelData();
		data.plan = new Plan();
		data.plan.name = "Now";
		data.plan.createdAt = now - 2 * DAY;
		data.history.add(new PlanRecord("Before", now - 20 * DAY, now - 10 * DAY, PlanRecord.COMPLETED, 7, 12));
		data.goals.add(reached(Skill.MAGIC, 60, 62, now - DAY));
		data.goals.add(reached(Skill.MINING, 40, 43, now - 15 * DAY));
		data.goals.add(reached(Skill.FISHING, 10, 20, now - 100 * DAY));

		List<HistoryView.Entry> entries = HistoryView.entries(data);

		assertEquals(3, entries.size());
		// The current plan first, then the plan before, then the goals from before plans were kept
		assertEquals("Now", entries.get(0).name);
		assertTrue(entries.get(0).current);
		assertEquals(1, entries.get(0).goalCount);
		assertEquals(2, entries.get(0).levels);
		assertEquals("Before", entries.get(1).name);
		assertEquals("completed", entries.get(1).outcome);
		// The numbers kept with the plan count, also when its old goals were trimmed
		assertEquals(7, entries.get(1).goalCount);
		assertEquals(12, entries.get(1).levels);
		assertEquals(1, entries.get(1).goals.size());
		assertEquals("Earlier goals", entries.get(2).name);
		assertEquals(10, entries.get(2).levels);
	}

	@Test
	public void noPlanAndNoGoalsMeansAnEmptyHistory()
	{
		assertTrue(HistoryView.entries(new PanelData()).isEmpty());
	}
}
