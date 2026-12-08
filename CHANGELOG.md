# Changelog

All notable changes to Progression Planner.

## Planned

Ideas for a later version. Nothing here is promised.

- A pop-up when you have every level for a quest or diary in your plan.
- A short GIF in the README of reaching a goal.
- Goals past level 99 and XP goals: virtual levels up to 126, XP goals up to 200M, and goals as an amount of XP
  ("gain 300k Attack XP").
- Quick start in the empty panel: buttons for a base level, a quest unlock or your own plan, with a short
  explanation.
- Fewer settings in view: the rarely used ones (info labels, progress bar label, level markers, on-screen tracker
  lines, skill tab canvas option) in a closed "Advanced" section.
- A History tab next to Plan: completed and replaced plans with the goals reached in them, so the Plan tab only
  shows what you are working on now.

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

## 1.0.0 (2026-12-07)

- First version.
