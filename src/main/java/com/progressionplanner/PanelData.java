package com.progressionplanner;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.runelite.api.Skill;

/**
 * A snapshot of everything the panel shows, built by the plugin on the client thread and read on the Swing thread.
 */
final class PanelData
{
	private static final SkillSession NONE = new SkillSession();

	List<Goal> goals = new ArrayList<>();
	Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
	// The plan ("New plan"), whether every goal of it is reached, and the goals still to come
	Plan plan;
	boolean planComplete;
	List<Plan.Step> upcoming = new ArrayList<>();
	// Plans that are over, oldest first (History tab)
	List<PlanRecord> history = new ArrayList<>();
	// After this long without XP a skill's tracker pauses
	long pauseMillis = 60_000L;
	// Quest and diary goals: lower boostable levels by a common boost
	boolean questBoosts;
	// Skills whose goal is on the game screen
	Set<Skill> canvas = EnumSet.noneOf(Skill.class);
	// The XP tracker of every skill: copies made at the game tick the data was made at
	Map<Skill, SkillSession> sessions = new EnumMap<>(Skill.class);
	// The time of the game tick the data was made at: "Paused" is judged by it, so it changes on a tick too
	long now;
	// Remembered usual XP per hour per skill (only skills trained long enough)
	Map<Skill, Double> rates = new EnumMap<>(Skill.class);
	// The goal cards' info labels (top left, top right, bottom left, bottom right) and progress bar label
	ProgressionPlannerConfig.InfoLabel[] infoLabels = {ProgressionPlannerConfig.InfoLabel.GAINED,
		ProgressionPlannerConfig.InfoLabel.LEFT, ProgressionPlannerConfig.InfoLabel.PER_HOUR,
		ProgressionPlannerConfig.InfoLabel.ACTIONS_LEFT};
	ProgressionPlannerConfig.InfoLabel barLabel = ProgressionPlannerConfig.InfoLabel.TIME_LEFT;
	boolean levelMarkers = true;
	// Time left rounded to whole days or hours (the "Time left" setting) instead of to the second
	boolean roundedTime;
	// Upcoming goals shown per list before "Show more"
	int upcomingShown = 3;
	// How much the top of the Plan tab tells about the plan ("Plan overview" setting)
	ProgressionPlannerConfig.Overview overview = ProgressionPlannerConfig.Overview.COMPACT;
	// The quests and diaries the plan was made for, judged now; empty for a plan of your own
	List<Checkpoints.Checkpoint> checkpoints = new ArrayList<>();
	boolean ironman;
	// Plan progress in levels instead of XP (the Levels / XP switch)
	boolean progressInLevels;
	// Whether the game's quest and diary icons are loaded (the checkpoints show them once they are)
	boolean questIcon;
	boolean diaryIcon;
	// The other parts of the Plan tab that are folded away (see GoalsView)
	final Set<String> collapsed = new HashSet<>();
	// Whether the Recently reached part is shown
	boolean showRecentlyReached = true;
	// For the "Finish date": today (days since 1970), the average hours trained per day (-1: not known yet)
	// and how many whole days were measured
	long today;
	double hoursPerDay = -1;
	int playDays;
	// The order of the parts of the Plan tab, top to bottom (see GoalsView.PARTS); dragged by their title
	List<String> partOrder = new ArrayList<>(GoalsView.PARTS);
	// Parts of the Plan tab that can be turned off in the settings
	boolean showPlanProgress = true;
	boolean showSkillOverview = true;
	boolean showUpcoming = true;
	boolean showCompleted = true;
	String playerName;
	WiseOldMan.Data wom;
	boolean womLoading;
	// The chart under "XP gained per skill": Wise Old Man's skill and period names
	String chartSkill = "overall";
	String chartPeriod = "week";
	boolean chartLoading;
	boolean womEnabled;

	/**
	 * What the panel's layout is made of, as text: which goals and upcoming goals there are, the plan, the settings
	 * and the WOM data. When it changes the whole panel is built again.
	 */
	String structureFingerprint()
	{
		StringBuilder b = new StringBuilder(512);
		for (Goal goal : goals)
		{
			b.append(goal.id).append(goal.status).append(';');
		}
		for (Plan.Step step : upcoming)
		{
			b.append(step.skill).append(step.from).append('-').append(step.to).append('/').append(step.toXp).append(step.method).append(',');
		}
		b.append('|').append(planComplete).append(plan == null ? "" : plan.target).append(plan == null ? "" : plan.method)
			.append(plan == null ? "" : plan.name)
			.append(new TreeSet<>(collapsed)).append(partOrder).append(canvas).append(pauseMillis).append(questBoosts)
			.append(Arrays.toString(infoLabels)).append(barLabel).append(levelMarkers).append(roundedTime).append(upcomingShown).append(overview).append(questIcon).append(diaryIcon).append(progressInLevels)
			.append(history.size()).append(history.isEmpty() ? 0 : history.get(history.size() - 1).endedAt)
			.append(plan == null ? "" : plan.sources.size()).append(plan == null ? "" : plan.finishedAt)
			.append(showPlanProgress).append(showRecentlyReached).append(showSkillOverview).append(showUpcoming).append(showCompleted)
			.append(playerName).append(womLoading).append(womEnabled).append(wom == null ? 0 : wom.fetchedAt)
			.append(chartSkill).append(chartPeriod).append(chartLoading).append(wom == null ? 0 : wom.charts.size())
			.append(wom == null ? 0 : wom.failedCharts.size());
		return b.toString();
	}

	/**
	 * What changes while you train, as text: the numbers, bars and times of the current goals, your levels (plan
	 * progress, skills in your plan) and the remembered rates. When only this changes, only the content of the Plan
	 * tab is built again, not the whole panel.
	 */
	String liveFingerprint()
	{
		StringBuilder b = new StringBuilder(256);
		for (Goal goal : goals)
		{
			if (goal.isOpen())
			{
				b.append(goal.id).append(goal.currentXp).append(GoalCard.cardText(goal, this)).append(';');
			}
		}
		for (Checkpoints.Checkpoint checkpoint : checkpoints)
		{
			b.append(checkpoint.item.key).append(checkpoint.status).append(checkpoint.details()).append(';');
		}
		return b.append('|').append(skillXp).append(roundedRates()).append(today).append(playDays)
			.append(Math.round(hoursPerDay * 10)).toString();
	}

	private String roundedRates()
	{
		StringBuilder b = new StringBuilder();
		rates.forEach((skill, rate) -> b.append(skill.ordinal()).append(':').append(Math.round(rate / 500)).append(','));
		return b.toString();
	}

	/**
	 * XP per hour to use for estimates: the remembered rate, or this session's rate when none is remembered yet.
	 * 0 when neither is known.
	 */
	double rate(Skill skill)
	{
		Double remembered = rates.get(skill);
		if (remembered != null && remembered > 0)
		{
			return remembered;
		}
		SkillSession session = sessions.get(skill);
		return session == null ? 0 : session.xpPerHour();
	}

	/**
	 * The XP session of a goal's skill (an empty one when there is none yet).
	 */
	SkillSession session(Goal goal)
	{
		SkillSession session = goal.skill == null ? null : sessions.get(goal.skill);
		return session == null ? NONE : session;
	}

	/**
	 * The open goals: the active goal first, then the AFK goal.
	 */
	List<Goal> activeGoals()
	{
		List<Goal> active = goals(Goal.Status.CURRENT);
		active.sort(Comparator.comparingInt(goal -> Plan.AFK.equals(goal.method) ? 1 : 0));
		return active;
	}

	List<Goal> goals(Goal.Status status)
	{
		List<Goal> result = new ArrayList<>();
		for (Goal goal : goals)
		{
			if (goal.status == status)
			{
				result.add(goal);
			}
		}
		return result;
	}
}
