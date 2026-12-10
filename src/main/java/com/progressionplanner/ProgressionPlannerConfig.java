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
	String CHECKPOINT_FOCUS_KEY = "checkpointFocus";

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
	 * How often the next goal of a quest or diary plan is a skill the next checkpoint still needs.
	 */
	enum CheckpointFocus
	{
		OFF("Off", 0),
		LIGHT("Light", 0.6),
		STRONG("Strong", 0.85);

		private final String label;
		private final double chance;

		CheckpointFocus(String label, double chance)
		{
			this.label = label;
			this.chance = chance;
		}

		double chance()
		{
			return chance;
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
		description = "How goals are made, and what happens when you reach one",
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
		name = "Overlay",
		description = "Your goals on the game screen, like the XP Tracker's on-screen tracker",
		position = 40,
		closedByDefault = true
	)
	String overlaySection = "overlay";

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
		description = "Adds a WOM tab that shows your XP gained per skill over a period you choose, fetched from "
			+ "wiseoldman.net",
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
		description = "A pop-up when a level-up gives you every level a quest or diary of your plan needs. Only for "
			+ "plans made from quests, diaries or templates.",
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
		description = "How many levels one goal is. Smart: big goals at low levels, where levels are quick (15 to 29 "
			+ "levels at level 1), smaller as levels take longer (1 to 3 in the 80s, 1 to 2 in the 90s). Fixed: "
			+ "a random size from 1 up to \"Levels per skill goal\". Used when a new plan is made.",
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
		description = "Only with Goal size Fixed: the largest goal in levels; each goal is 1 up to this many levels. "
			+ "Does nothing with Smart. Used when a new plan is made.",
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
		description = "Which skill the next goal is for. Random: any skill of the plan. Mostly low: random, but low "
			+ "skills come up more often. Lowest first: always your lowest skill. Never the same skill twice in "
			+ "a row. Used when a new plan is made.",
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
		description = "Plans made from quests or diaries, and their checkpoints: where a quest allows a boost, plan the "
			+ "level minus a common boost (such as +5 Agility from a summer pie) and count it as ready at that "
			+ "level",
		position = 1,
		section = experimentalSection
	)
	default boolean questBoosts()
	{
		return false;
	}

	// ------------------------------------------------------------------ tracker

	@ConfigItem(
		keyName = CHECKPOINT_FOCUS_KEY,
		name = "Checkpoint focus",
		description = "Plans made from quests or diaries: how often the next goal is a skill the next checkpoint still "
			+ "needs (quests you must do first come first). Such a goal stops at the level that checkpoint needs. Off: "
			+ "never. Light: about 6 in 10 goals. Strong: about 8 in 10. Changing it puts your upcoming goals "
			+ "in a new order; your current goals stay.",
		position = 9,
		section = goalsSection
	)
	default CheckpointFocus checkpointFocus()
	{
		return CheckpointFocus.LIGHT;
	}

	@ConfigItem(
		keyName = "questMenu",
		name = "Plan levels menu option",
		description = "Right-click a quest in the quest list, or an area in the achievement diary tab, and choose "
			+ "Plan levels to make a new plan of the levels it needs",
		position = 10,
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
		description = "What the top of the Plan tab shows. Compact: progress, levels gained, goals reached, skills "
			+ "done, the training time left, the next checkpoint and the last thing reached. Extended: also the "
			+ "start date, three checkpoints and three things reached. Off: the plain Plan progress part.",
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
		description = "With Plan overview Off: the Plan progress part (how much of the plan is done and about how long "
			+ "the rest takes). With Compact or Extended: the training time left in Overview.",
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
		description = "The Skills in your plan part: every skill of the plan from its start level to the level wanted, "
			+ "with a progress bar",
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
		description = "The Upcoming goals part: the goals after your current ones, in an Active and an AFK list. Drag a "
			+ "goal to change the order.",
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
		description = "The History tab: your plans per year, with their dates, the goals reached and the levels gained",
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
		name = "Top left",
		description = "What the goal card shows top left, such as XP gained, XP left or XP per hour",
		position = 3,
		section = trackerSection
	)
	default InfoLabel infoTopLeft()
	{
		return InfoLabel.GAINED;
	}

	@ConfigItem(
		keyName = "infoTopRight",
		name = "Top right",
		description = "What the goal card shows top right, such as XP gained, XP left or XP per hour",
		position = 4,
		section = trackerSection
	)
	default InfoLabel infoTopRight()
	{
		return InfoLabel.LEFT;
	}

	@ConfigItem(
		keyName = "infoBottomLeft",
		name = "Bottom left",
		description = "What the goal card shows bottom left, such as XP gained, XP left or XP per hour",
		position = 5,
		section = trackerSection
	)
	default InfoLabel infoBottomLeft()
	{
		return InfoLabel.PER_HOUR;
	}

	@ConfigItem(
		keyName = "infoBottomRight",
		name = "Bottom right",
		description = "What the goal card shows bottom right, such as XP gained, XP left or XP per hour",
		position = 6,
		section = trackerSection
	)
	default InfoLabel infoBottomRight()
	{
		return InfoLabel.ACTIONS_LEFT;
	}

	@ConfigItem(
		keyName = "barLabel",
		name = "Bar label",
		description = "What the middle of a goal card's progress bar shows while its tracker runs. It shows \"Paused\" "
			+ "when the tracker is paused.",
		position = 7,
		section = trackerSection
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
		description = "A small mark in the progress bar at every level between the goal's start and end, for goals of "
			+ "more than one level",
		position = 9,
		section = trackerSection
	)
	default boolean levelMarkers()
	{
		return true;
	}

	// ------------------------------------------------------------------ overlay

	@ConfigItem(
		keyName = "canvasMenu",
		name = "Add skill tab canvas menu option",
		description = "Adds \"Add to canvas\" to the right-click menu of a skill with a goal in the skills tab: shows "
			+ "that goal on the game screen (or removes it). Right-clicking a goal in the panel does the same. "
			+ "The game screen is empty again after logging out.",
		position = 1,
		section = overlaySection
	)
	default boolean canvasMenu()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayLeftLabel",
		name = "Top line",
		description = "What a goal on the game screen shows on its top line",
		position = 2,
		section = overlaySection
	)
	default InfoLabel overlayLeftLabel()
	{
		return InfoLabel.PER_HOUR;
	}

	@ConfigItem(
		keyName = "overlayRightLabel",
		name = "Bottom line",
		description = "What a goal on the game screen shows on its bottom line",
		position = 3,
		section = overlaySection
	)
	default InfoLabel overlayRightLabel()
	{
		return InfoLabel.TIME_LEFT;
	}
}
