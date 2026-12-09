package com.progressionplanner;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * The plugin's settings (gear icon next to the plugin). Never rename a keyName or an enum value: RuneLite would
 * forget the saved setting.
 */
@ConfigGroup(ProgressionPlannerPlugin.CONFIG_GROUP)
public interface ProgressionPlannerConfig extends Config
{
	/**
	 * Which skill comes next when a new goal is cut into small goals.
	 */
	enum Strategy
	{
		RANDOM("Random"),
		LOW_WEIGHTED("Mostly low"),
		LOWEST_LEVEL("Lowest first");

		private final String label;

		Strategy(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/**
	 * How many levels one goal is.
	 */
	enum GoalSize
	{
		SMART("Smart"),
		FIXED("Fixed");

		private final String label;

		GoalSize(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/**
	 * What a goal card (or the on-screen tracker) shows in a spot, like the XP Tracker's info labels.
	 */
	enum InfoLabel
	{
		GAINED("Gained"),
		LEFT("Left"),
		PER_HOUR("Per hour"),
		DONE("Done %"),
		TIME_LEFT("Time left"),
		ACTIONS_DONE("Actions done"),
		ACTIONS_LEFT("Actions left"),
		ACTIONS_PER_HOUR("Actions per hour"),
		NONE("Nothing");

		private final String label;

		InfoLabel(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/**
	 * How a time left is written: to the second like RuneLite's XP Tracker, or rounded so it changes less often.
	 */
	enum TimeFormat
	{
		EXACT("Exact"),
		ROUNDED("Rounded");

		private final String label;

		TimeFormat(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	/**
	 * How much the top of the Plan tab tells about the plan as a whole.
	 */
	enum Overview
	{
		OFF("Off"),
		COMPACT("Compact"),
		EXTENDED("Extended");

		private final String label;

		Overview(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigSection(
		name = "Goals",
		description = "How a new plan is cut into small goals",
		position = 10
	)
	String goalsSection = "goals";

	@ConfigSection(
		name = "Panel",
		description = "What the Plan tab shows, and whether there is a History tab",
		position = 20
	)
	String goalsTabSection = "goalsTab";

	@ConfigSection(
		name = "Tracker",
		description = "The goal cards, which work like RuneLite's XP Tracker",
		position = 30,
		closedByDefault = true
	)
	String trackerSection = "tracker";

	@ConfigSection(
		name = "Advanced",
		description = "What the goal cards and the on-screen tracker show; most players never need to change these",
		position = 45,
		closedByDefault = true
	)
	String advancedSection = "advanced";

	@ConfigSection(
		name = "Experimental",
		description = "Settings that may still change or go away",
		position = 50,
		closedByDefault = true
	)
	String experimentalSection = "experimental";

	// ------------------------------------------------------------------ general

	@ConfigItem(
		keyName = "celebrationSound",
		name = "Celebration sound",
		description = "A short fanfare when you reach a goal, and a bigger one when your plan is done",
		position = 4,
		section = goalsSection
	)
	default boolean celebrationSound()
	{
		return true;
	}

	@ConfigItem(
		keyName = "wiseOldMan",
		name = "Wise Old Man",
		description = "Show the WOM tab with your data from wiseoldman.net",
		warning = "This feature submits your IP address and your RuneScape name to a 3rd-party server not controlled or "
			+ "verified by RuneLite developers",
		position = 1
	)
	default boolean wiseOldMan()
	{
		return false;
	}

	// ------------------------------------------------------------------ goals

	@ConfigItem(
		keyName = "completionPopup",
		name = "Goal reached pop-up",
		description = "A short pop-up at the top of the game screen when you reach a goal",
		position = 1,
		section = goalsSection
	)
	default boolean completionPopup()
	{
		return true;
	}

	@ConfigItem(
		keyName = "planPopup",
		name = "Plan completed pop-up",
		description = "A bigger pop-up at the top of the game screen when every goal of your plan is reached",
		position = 2,
		section = goalsSection
	)
	default boolean planPopup()
	{
		return true;
	}

	@ConfigItem(
		keyName = "levelsReadyPopup",
		name = "Levels ready pop-up",
		description = "Plans made from a quest, diary or template: a pop-up when a level-up gives you every level for "
			+ "one of its quests or diaries",
		position = 3,
		section = goalsSection
	)
	default boolean levelsReadyPopup()
	{
		return false;
	}

	@ConfigItem(
		keyName = "goalSize",
		name = "Goal size",
		description = "Smart: big goals at low levels, where levels are quick (15 to 29 levels at level 1), getting "
			+ "smaller as levels take longer (1 to 3 in the 80s, 1 to 2 in the 90s), each a random size in that "
			+ "range. Fixed: 1 up to \"Levels per skill goal\" levels. Used when you make a new plan.",
		position = 6,
		section = goalsSection
	)
	default GoalSize goalSize()
	{
		return GoalSize.SMART;
	}

	@Range(min = 1, max = 98)
	@ConfigItem(
		keyName = "maxStep",
		name = "Levels per skill goal",
		description = "With the fixed goal size: a goal is 1 up to this many levels. Used when you make a new plan.",
		position = 7,
		section = goalsSection
	)
	default int maxStep()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "strategy",
		name = "Skill order",
		description = "Which skill comes next in your plan: random, mostly low skills, or lowest first. "
			+ "Used when you make a new plan.",
		position = 8,
		section = goalsSection
	)
	default Strategy strategy()
	{
		return Strategy.RANDOM;
	}

	@ConfigItem(
		keyName = "questBoosts",
		name = "Count stat boosts",
		description = "Quest and diary goals: where a level may be boosted, aim lower by what a common boost gives "
			+ "(e.g. +5 Agility from a summer pie)",
		position = 1,
		section = experimentalSection
	)
	default boolean questBoosts()
	{
		return false;
	}

	// ------------------------------------------------------------------ tracker

	@ConfigItem(
		keyName = "questMenu",
		name = "Plan levels menu option",
		description = "Right-click a quest in the quest list, or an area in the achievement diary tab, and choose "
			+ "Plan levels to make a new plan of the levels it needs",
		position = 9,
		section = goalsSection
	)
	default boolean questMenu()
	{
		return true;
	}

	// ------------------------------------------------------------------ goals tab

	@ConfigItem(
		keyName = "planOverview",
		name = "Plan overview",
		description = "Compact: progress, goals reached and the next quest or diary under the plan's name. Extended: an "
			+ "Overview part (in place of Plan progress) with levels gained, the time left, the next checkpoints and "
			+ "what you reached lately. Off: only the name.",
		position = -1,
		section = goalsTabSection
	)
	default Overview planOverview()
	{
		return Overview.COMPACT;
	}

	@ConfigItem(
		keyName = "showPlanProgress",
		name = "Show plan progress",
		description = "How much of your plan is done and about how long the rest takes (with the Extended plan "
			+ "overview it is part of Overview)",
		position = 0,
		section = goalsTabSection
	)
	default boolean showPlanProgress()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showSkillOverview",
		name = "Show skills in your plan",
		description = "Every skill of your plan with the level wanted and a progress bar",
		position = 1,
		section = goalsTabSection
	)
	default boolean showSkillOverview()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showUpcoming",
		name = "Show upcoming goals",
		description = "The next goal of every skill, which you can drag to change the order",
		position = 2,
		section = goalsTabSection
	)
	default boolean showUpcoming()
	{
		return true;
	}

	@Range(min = 1, max = Plan.MAX_UPCOMING)
	@ConfigItem(
		keyName = "upcomingShown",
		name = "Upcoming goals shown",
		description = "How many upcoming goals the Active and the AFK list each show before \"Show more\" "
			+ "(" + Plan.MAX_UPCOMING + " = all)",
		position = 3,
		section = goalsTabSection
	)
	default int upcomingShown()
	{
		return 3;
	}

	@ConfigItem(
		keyName = "showCompleted",
		name = "Show History tab",
		description = "The History tab: your plans per year, with the goals reached in them",
		position = 4,
		section = goalsTabSection
	)
	default boolean showCompleted()
	{
		return true;
	}

	@Range(max = 60)
	@Units(Units.MINUTES)
	@ConfigItem(
		keyName = "pauseMinutes",
		name = "Pause tracking after",
		description = "A skill's XP per hour only counts time while you gain XP in it. After this many minutes "
			+ "without XP its tracker pauses (like RuneLite's XP Tracker). 0 = never pause by itself.",
		position = 1,
		section = trackerSection
	)
	default int pauseMinutes()
	{
		return 1;
	}

	@ConfigItem(
		keyName = "pauseOnLogout",
		name = "Pause on logout",
		description = "Pause every skill's tracker when you log out",
		position = 2,
		section = trackerSection
	)
	default boolean pauseOnLogout()
	{
		return true;
	}

	@ConfigItem(
		keyName = "infoTopLeft",
		name = "Top-left info label",
		description = "What the goal card shows top left",
		position = 1,
		section = advancedSection
	)
	default InfoLabel infoTopLeft()
	{
		return InfoLabel.GAINED;
	}

	@ConfigItem(
		keyName = "infoTopRight",
		name = "Top-right info label",
		description = "What the goal card shows top right",
		position = 2,
		section = advancedSection
	)
	default InfoLabel infoTopRight()
	{
		return InfoLabel.LEFT;
	}

	@ConfigItem(
		keyName = "infoBottomLeft",
		name = "Bottom-left info label",
		description = "What the goal card shows bottom left",
		position = 3,
		section = advancedSection
	)
	default InfoLabel infoBottomLeft()
	{
		return InfoLabel.PER_HOUR;
	}

	@ConfigItem(
		keyName = "infoBottomRight",
		name = "Bottom-right info label",
		description = "What the goal card shows bottom right",
		position = 4,
		section = advancedSection
	)
	default InfoLabel infoBottomRight()
	{
		return InfoLabel.ACTIONS_LEFT;
	}

	@ConfigItem(
		keyName = "barLabel",
		name = "Progress bar label",
		description = "What the middle of the progress bar shows while the tracker runs (\"Paused\" when it does not)",
		position = 5,
		section = advancedSection
	)
	default InfoLabel barLabel()
	{
		return InfoLabel.TIME_LEFT;
	}

	@ConfigItem(
		keyName = "timeLeftFormat",
		name = "Time left",
		description = "Exact: to the second, like RuneLite's XP Tracker (\"5 hours 22:12\"). Rounded: whole days or "
			+ "hours (\"2 days\", \"5 hours\", \"< 1 hour\"), so it changes less often. For the goal cards "
			+ "and the on-screen tracker.",
		position = 8,
		section = trackerSection
	)
	default TimeFormat timeLeftFormat()
	{
		return TimeFormat.EXACT;
	}

	@ConfigItem(
		keyName = "levelMarkers",
		name = "Show intermediate level markers",
		description = "For goals over more than one level: a mark in the bar at every level in between",
		position = 6,
		section = advancedSection
	)
	default boolean levelMarkers()
	{
		return true;
	}

	// ------------------------------------------------------------------ overlay

	@ConfigItem(
		keyName = "canvasMenu",
		name = "Add skill tab canvas menu option",
		description = "Right-click a skill with a goal in the skills tab to add its goal to the game screen "
			+ "(Add to canvas), or remove it. Right-clicking a goal in the panel does the same. "
			+ "After logging out the game screen is empty again.",
		position = 10,
		section = trackerSection
	)
	default boolean canvasMenu()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayLeftLabel",
		name = "On-screen tracker display mode (top)",
		description = "What a goal on the game screen shows on its top line",
		position = 7,
		section = advancedSection
	)
	default InfoLabel overlayLeftLabel()
	{
		return InfoLabel.PER_HOUR;
	}

	@ConfigItem(
		keyName = "overlayRightLabel",
		name = "On-screen tracker display mode (bottom)",
		description = "What a goal on the game screen shows on its bottom line",
		position = 8,
		section = advancedSection
	)
	default InfoLabel overlayRightLabel()
	{
		return InfoLabel.TIME_LEFT;
	}
}
