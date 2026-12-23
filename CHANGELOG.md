# Changelog

All notable changes to Progression Planner.

## Planned

Ideas for a later version. Nothing here is promised.

- A short GIF in the README of reaching a goal.
- Goals past level 99: virtual levels up to 126 and XP goals up to 200M.

## 1.1.3 (2026-12-23)

### Fixes

- Upcoming goals you already reached elsewhere (on mobile, say, or with the plugin off) no longer stay in the list as
  still to do. They are dropped when you log in, or as soon as your XP reaches them.

## 1.1.2 (2026-12-21)

### Fixes

- The XP tracker only tracks the skills of your current goals (the Active and the AFK goal). A little XP now and then
  in another skill (Hitpoints while questing, say) no longer pulls that skill's XP/hr down, so the time estimate and
  the Finish date no longer drift. That XP still counts for your levels and your plan, only not for the XP/hr.
- A test run of the plugin no longer marks the "updated" chat message as seen, so the Plugin Hub version still
  shows it.

## 1.1.1 (2026-12-19)

### New

- Extended overview: "Finish date", the date the plan is likely done. It is the training time left at the hours
  you train per day: the plugin measures the time any skill's tracker runs (not paused) per day, keeps the last 14
  days per account, and averages the whole days (not today; days you did not play count as 0). Known after 3 whole
  days ("known in 2 days" until then).
- "Recently reached" is a part of its own in the Plan tab, with the last three goals reached (and quests or diaries
  done), newest first. Like the other parts it can be folded and dragged; new setting "Show recently reached" (Panel,
  on by default). It is no longer inside Overview. A saved part order from 1.1.0 gets it right after Overview.
- A short red chat message at the next login tells players of an earlier version that the plugin was updated to
  1.1.1 and what is new (once; new users do not get it).

## 1.1.0 (2026-12-12)

### Fixes

- A goal card cut off a long value when the right column fitted but the left did not ("XP Gained: 260.5" for
  260.5k). The left column now gets the room it needs, or uses its short caption ("Gained:").
- A quest that must be finished before another no longer counts as done once it is started. Only quests that just
  have to be started (such as Desert Treasure I for Curse of the Empty Lord) count as done when started, so the levels
  of a started but unfinished quest stay in the plan and the checkpoints.
- WOM tab: when you switch accounts while Wise Old Man data is still loading, the new account's data is loaded right
  after. Data that arrives after Wise Old Man (or the plugin) was switched off is no longer kept, and no new request
  is started then. After "too many requests" (HTTP 429) nothing is asked for a minute.
- Import code no longer fails when you already have every level of the shared plan: it says so.
- The XP rate memory's description now says what it does: past 10 hours, older training counts less and less.
- Saving when RuneLite closes or the plugin is turned off now happens on the client thread, never at the same moment
  as a game tick changes the goals.
- The quest data tool writes the Quest Helper commit it used into the data, and can make the same data again from
  that commit.
- Clearer setting descriptions, saying what each one does. Shorter names for the goal card labels (Top left, Top
  right, Bottom left, Bottom right, Bar label) and the on-screen lines (Top line, Bottom line), so they are no longer
  cut off. The settings themselves did not change.
- The Quests and Diaries windows are small again: a short explanation that wraps, a narrower list and the search field
  ready to type in.
- Goal cards: an info label that is too wide for its spot (such as "Actions left: 32.0k") is no longer cut off. The
  right column moves left when it needs the room, and uses a shorter caption ("Act. left:") when even that is not
  enough.
- Plan progress: the time estimate is rounded, so it no longer changes all the time.

### New

- Setting "Goals" (Goals): Levels (default), XP, Mixed or From level. XP goals are an amount of XP ("Mining +100k
  XP") instead of whole levels: about 20k at level 10, 100k at 50, 300k at 80 and 400k at 95 with the Smart goal
  size (a little more or less each time, rounded), or the XP of 1 up to "Levels per skill goal" levels with Fixed. The
  last one of a skill ends exactly at the level wanted, and with checkpoint focus at the level a checkpoint needs.
  Mixed makes about half of each; From level makes level goals up to "XP goals from level" (new setting, default 70)
  and XP goals from there. Goal cards, the on-screen tracker, Upcoming goals and the pop-up show "+100k XP". An XP
  goal stays an XP goal when it goes back into the upcoming goals (Replace with, Switch to AFK / Active, Save
  current plan).
- Edit plan (Plan menu, or right-click the plan's name): change the level or method of a skill, add a skill or take
  one out, and rename the plan, without starting over. Goals you reached and the history stay; current goals stay
  unless their skill was taken out, moved to the other method or now goes past the new level. The upcoming goals are
  made again from your levels now (with checkpoint focus in a quest or diary plan).
- New plan: Quests and Diaries let you tick several at once; their levels, and those of the quests before them, are
  filled in together (the highest level needed per skill), and they are all checkpoints of the plan. The window shows
  what is ticked, and says so when nothing matches the search.
- Saved plans: Copy code and Import code, to share a plan. The code holds the plan's name, levels, methods and quests,
  not your levels or progress; an imported plan starts at your own levels.
- WOM tab: "Loaded today, 22:15" with a Refresh button (at most once every 15 seconds).
- The plan's time estimate is in hours of training ("Training left: 166 hours"; "About 166 hours of training left"),
  never in days, so it does not read as days on the calendar.
- After updating, a short red message in the chat at the next login says the plugin was updated and where to read
  what changed. Once per version; new users do not get it.
- The parts of the Plan tab (Current plan, Current goals, Overview, Skills in your plan, Upcoming goals) can be put in
  another order: drag a title up or down; an orange line shows where it goes. Right-click a title for "Reset panel
  order". Clicking a title still folds it.
- Setting "Checkpoint focus" (Goals): Off, Light (default) or Strong. In a plan made from quests or diaries, the
  skills the next checkpoint still needs come up more often, the quests to do first before the quests that need
  them, and such a goal ends at the level the checkpoint needs. Other skills of the plan still come up in between.
  Changing it puts the upcoming goals in a new order; open goals stay.
- "Levels per skill goal" (with the Fixed goal size) now goes up to 98 (was 10), so one goal can be 1 to 99.
- Setting "Upcoming goals shown" (Plan tab): how many upcoming goals the Active and the AFK list each show before
  "Show more", from 1 up to all. Default 3 (was always 5).
- Setting "Time left" (Tracker): Exact, to the second like RuneLite's XP Tracker (the default), or Rounded to whole
  days or hours ("5 hours", "< 1 hour"). For the goal cards and the on-screen tracker.
- Right-click a goal or an upcoming goal and choose "Switch to AFK" or "Switch to Active" to train that skill the
  other way from now on, with all its goals.
- Plan overview (setting "Plan overview" in Panel: Off, Compact or Extended): an Overview part in place of Plan
  progress, with the plan's progress, three tiles (levels gained, goals reached, skills done), the time in a framed
  box, the next checkpoints and what you reached lately. Compact shows the tiles, the training time left, one checkpoint
  and the last thing reached; Extended also the start date, three checkpoints and three things reached. Off keeps the
  plain Plan progress.
- Checkpoints: a plan made from a quest, diary or template remembers them. Its checkpoints are those quests and
  diaries plus every quest still to do before them, as far back as the chain goes. For each one it shows whether its
  levels are ready, how many skills are left, or what has to be done first ("blocked": a quest, a combat level or quest
  points). At most three are shown: what you can do now first. Items are not checked.
- Levels / XP switch in Plan progress (and in Overview): count how far the plan is in levels ("64 of 110 levels")
  or in XP ("2.9M of 9.4M XP"), the default as before. The compact overview follows it; Skills in your plan always
  counts in XP. The plugin remembers the choice.
- Skills in your plan shows where each skill started and where it goes ("Mining  40 → 70").
- The settings section "Plan tab" is now "Panel" (it also turns the History tab on or off).
- WOM tab, XP gained per skill: a 3 months period, and "Custom..." for the last number of days you choose.
- History tab (next to Plan): your plans per year, newest first: the current one, completed ones (✔) and replaced
  or cleared ones, each with its dates, the goals reached and the levels gained. Click a plan to see its goals.
  Goals from before this version are under "Earlier goals". A total at the bottom. The Completed list moved from
  the Plan tab into it, so the Plan tab only shows what you are working on now. "Show completed goals" is now
  "Show History tab".
- Quick start: without a plan, the Plan tab shows what a plan is and five buttons: a base level for every skill,
  templates, levels for a quest, levels for a diary, or your own plan. Each opens New plan with that choice.
- One Plan menu at the bottom of the panel instead of three buttons: New plan, Saved plans, Save current plan,
  Rename plan and Clear plan.
- Hover over a goal's progress bar to see its XP now and needed, what is left in XP and levels, and when it started.
- The checkpoints show the game's own quest icon (blue) and achievement diary icon (green).
- Hover over a goal's name to see which quests and diaries of the plan it counts toward.
- Setting "Levels ready pop-up" (Goals, off by default): a pop-up when a level-up gives you every level for a quest
  or diary of the plan.
- The quest and diary data now also has the combat level and quest points they need, and knows when a quest only
  has to be started.

## 1.0.0 (2026-12-07)

- First version.
