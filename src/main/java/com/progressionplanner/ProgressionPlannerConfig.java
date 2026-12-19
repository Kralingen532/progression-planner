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
	 * Which goals a plan is cut into: whole levels, XP amounts, both, or XP from a level on.
	 */
	enum GoalType
	{
		LEVELS("Levels"),
		MIXED("Mixed"),
		XP("XP"),
		FROM_LEVEL("From level");

		private final String label;

		GoalType(String label)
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
		description = "How goals are made, and what happens when you<br>reach one",
		position = 10
	)
	String goalsSection = "goals";

	@ConfigSection(
		name = "Panel",
		description = "What the Plan tab shows, and whether there is a<br>History tab",
		position = 20
	)
	String goalsTabSection = "goalsTab";

	@ConfigSection(
		name = "Tracker",
		description = "The goal cards, which work like RuneLite's XP<br>Tracker",
		position = 30,
		closedByDefault = true
	)
	String trackerSection = "tracker";

	@ConfigSection(
		name = "Overlay",
		description = "Your goals on the game screen, like the XP<br>Tracker's on-screen tracker",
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
		description = "A short fanfare when you reach a goal, and a<br>bigger one when your plan is done",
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
		description = "Adds a WOM tab that shows your XP gained per<br>"
			+ "skill over a period you choose, fetched from<br>wiseoldman.net",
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
		description = "A short pop-up at the top of the game screen<br>when you reach a goal",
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
		description = "A bigger pop-up at the top of the game screen<br>when every goal of your plan is reached",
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
		description = "A pop-up when a level-up gives you every level a<br>"
			+ "quest or diary of your plan needs. Only for<br>"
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
		description = "How many levels one goal is.<br>Smart: big goals at low levels, where levels are<br>"
			+ "quick (15 to 29 levels at level 1), smaller as<br>"
			+ "levels take longer (1 to 3 in the 80s, 1 to 2 in<br>the 90s).<br>"
			+ "Fixed: a random size from 1 up to \"Levels per<br>"
			+ "skill goal\". XP goals follow it too (see Goals).<br>Used when a new plan is made.",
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
		description = "Only with Goal size Fixed: the largest goal in<br>"
			+ "levels; each goal is 1 up to this many levels.<br>Does nothing with Smart.<br>"
			+ "Used when a new plan is made.",
		position = 7,
		section = goalsSection
	)
	default int maxStep()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "goalType",
		name = "Goals",
		description = "What a goal is.<br>Levels: whole levels (\"Mining 50 → 52\").<br>"
			+ "XP: an amount of XP (\"Mining +100k XP\"), bigger<br>"
			+ "at higher levels: about 20k at level 10, 100k at<br>50, 300k at 80 and 400k at 95.<br>"
			+ "Mixed: both, about half of each.<br>From level: whole levels up to \"XP goals from<br>"
			+ "level\", XP goals from there.<br>Used when a new plan is made, and when Edit plan<br>"
			+ "or Checkpoint focus makes the upcoming goals<br>again.",
		position = 8,
		section = goalsSection
	)
	default GoalType goalType()
	{
		return GoalType.LEVELS;
	}

	@Range(min = 2, max = 98)
	@ConfigItem(
		keyName = "xpGoalsFrom",
		name = "XP goals from level",
		description = "Only with Goals set to From level: below this<br>"
			+ "level goals are whole levels, from this level on<br>they are amounts of XP.",
		position = 9,
		section = goalsSection
	)
	default int xpGoalsFrom()
	{
		return 70;
	}

	@ConfigItem(
		keyName = "strategy",
		name = "Skill order",
		description = "Which skill the next goal is for.<br>Random: any skill of the plan.<br>"
			+ "Mostly low: random, but low skills come up more<br>often.<br>"
			+ "Lowest first: always your lowest skill. Never<br>the same skill twice in a row.<br>"
			+ "Used when a new plan is made.",
		position = 10,
		section = goalsSection
	)
	default Strategy strategy()
	{
		return Strategy.RANDOM;
	}

	@ConfigItem(
		keyName = "questBoosts",
		name = "Count stat boosts",
		description = "Plans made from quests or diaries, and their<br>"
			+ "checkpoints: where a quest allows a boost, plan<br>"
			+ "the level minus a common boost (such as +5<br>"
			+ "Agility from a summer pie) and count it as ready<br>at that level",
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
		description = "Plans made from quests or diaries: how often the<br>"
			+ "next goal is a skill the next checkpoint still<br>"
			+ "needs (quests you must do first come first).<br>"
			+ "Such a goal stops at the level that checkpoint<br>needs.<br>Off: never.<br>"
			+ "Light: about 6 in 10 goals.<br>Strong: about 8 in 10.<br>"
			+ "Changing it puts your upcoming goals in a new<br>order; your current goals stay.",
		position = 11,
		section = goalsSection
	)
	default CheckpointFocus checkpointFocus()
	{
		return CheckpointFocus.LIGHT;
	}

	@ConfigItem(
		keyName = "questMenu",
		name = "Plan levels menu option",
		description = "Right-click a quest in the quest list, or an<br>"
			+ "area in the achievement diary tab, and choose<br>"
			+ "Plan levels to make a new plan of the levels it<br>needs",
		position = 12,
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
		description = "What the top of the Plan tab shows.<br>"
			+ "Compact: progress, levels gained, goals reached,<br>"
			+ "skills done, the training time left and the next<br>"
			+ "checkpoint.<br>"
			+ "Extended: also the start date, the date you are<br>"
			+ "likely done and three checkpoints.<br>"
			+ "Off: the plain Plan progress part.",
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
		description = "With Plan overview Off: the Plan progress part<br>"
			+ "(how much of the plan is done and about how long<br>the rest takes).<br>"
			+ "With Compact or Extended: the training time left<br>in Overview.",
		position = 0,
		section = goalsTabSection
	)
	default boolean showPlanProgress()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showRecentlyReached",
		name = "Show recently reached",
		description = "The Recently reached part: the last three goals<br>"
			+ "you reached in your plan, newest first.",
		position = 1,
		section = goalsTabSection
	)
	default boolean showRecentlyReached()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showSkillOverview",
		name = "Show skills in your plan",
		description = "The Skills in your plan part: every skill of the<br>"
			+ "plan from its start level to the level wanted,<br>with a progress bar",
		position = 2,
		section = goalsTabSection
	)
	default boolean showSkillOverview()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showUpcoming",
		name = "Show upcoming goals",
		description = "The Upcoming goals part: the next goal of every<br>"
			+ "skill, in an Active and an AFK list. Drag a goal<br>to change the order.",
		position = 3,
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
		position = 4,
		section = goalsTabSection
	)
	default int upcomingShown()
	{
		return 3;
	}

	@ConfigItem(
		keyName = "showCompleted",
		name = "Show History tab",
		description = "The History tab: your plans per year, with their<br>"
			+ "dates, the goals reached and the levels gained",
		position = 5,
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
		description = "A skill's XP per hour only counts time while you<br>"
			+ "gain XP in it. After this many minutes without<br>"
			+ "XP its tracker pauses (like RuneLite's XP<br>Tracker). 0 = never pause by itself.",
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
		description = "What the goal card shows top left, such as XP<br>gained, XP left or XP per hour",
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
		description = "What the goal card shows top right, such as XP<br>gained, XP left or XP per hour",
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
		description = "What the goal card shows bottom left, such as XP<br>gained, XP left or XP per hour",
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
		description = "What the goal card shows bottom right, such as<br>XP gained, XP left or XP per hour",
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
		description = "What the middle of a goal card's progress bar<br>"
			+ "shows while its tracker runs. It shows \"Paused\"<br>when the tracker is paused.",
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
		description = "Exact: to the second, like RuneLite's XP Tracker<br>(\"5 hours 22:12\").<br>"
			+ "Rounded: whole days or hours (\"2 days\", \"5<br>"
			+ "hours\", \"< 1 hour\"), so it changes less often.<br>"
			+ "For the goal cards and the on-screen tracker.",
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
		description = "A small mark in the progress bar at every level<br>"
			+ "between the goal's start and end, for goals of<br>more than one level",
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
		description = "Adds \"Add to canvas\" to the right-click menu of<br>"
			+ "a skill with a goal in the skills tab: shows<br>"
			+ "that goal on the game screen (or removes it).<br>"
			+ "Right-clicking a goal in the panel does the<br>"
			+ "same. The game screen is empty again after<br>logging out.",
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
		description = "What a goal on the game screen shows on its top<br>line",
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
		description = "What a goal on the game screen shows on its<br>bottom line",
		position = 3,
		section = overlaySection
	)
	default InfoLabel overlayRightLabel()
	{
		return InfoLabel.TIME_LEFT;
	}
}
