# Changelog

All notable changes to Progression Planner.

## Planned

Ideas for a later version. Nothing here is promised.

- A short GIF in the README of reaching a goal.
- Goals past level 99 and XP goals: virtual levels up to 126, XP goals up to 200M, and goals as an amount of XP
  ("gain 300k Attack XP").

## 1.1.0 (not released yet)

### Fixes

- Goal cards: an info label that is too wide for its spot (such as "Actions left: 32.0k") is no longer cut off. The
  right column moves left when it needs the room, and uses a shorter caption ("Act. left:") when even that is not
  enough.
- Plan progress: the time estimate is rounded (whole days, whole hours, or steps of 5 minutes below an hour), so it
  no longer changes all the time.

### New

- "Levels per skill goal" (with the Fixed goal size) now goes up to 98 (was 10), so one goal can be 1 to 99.
- Setting "Upcoming goals shown" (Plan tab): how many upcoming goals the Active and the AFK list each show before
  "Show more", from 1 up to all. Default 3 (was always 5).
- Setting "Time left" (Tracker): Exact, to the second like RuneLite's XP Tracker (the default), or Rounded to whole
  days or hours ("5 hours", "< 1 hour"). For the goal cards and the on-screen tracker.
- Right-click a goal or an upcoming goal and choose "Switch to AFK" or "Switch to Active" to train that skill the
  other way from now on, with all its goals.
- Plan overview (setting "Plan overview" in Plan tab: Off, Compact or Extended).
  - Compact (the default): under the plan's name, how far the plan is, the goals reached, the next quest or diary and
    the last thing reached.
  - Extended: an Overview part in place of Plan progress: levels gained, goals reached, skills done, the start date
    and the time remaining in a framed list with icons, and under it the next checkpoints and the last three things
    reached (goals, quests and diaries).
- Checkpoints: a plan made from a quest, diary or template remembers them. Its checkpoints are those quests and
  diaries plus every quest still to do before them, as far back as the chain goes. For each one it shows whether its
  levels are ready, how many skills are left, or what has to be done first (a quest, a combat level or quest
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
