# Progression Planner

A RuneLite plugin that turns a big skilling plan into small goals you can actually finish.

Tell it where you want to be, for example 70 Mining, 60 Fishing and 55 Agility, or everything you need for a certain
quest like Recipe for Disaster. The plugin cuts that into small goals of a few levels each, keeps **one Active and
one AFK goal** open at a time, and tracks each of them like RuneLite's XP Tracker. Reach a goal and the next one
starts on its own.

![The Plan tab with an Active and an AFK goal, plan progress and upcoming goals](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/plan-tab.png)

## Contents

- [Making a plan](#making-a-plan)
- [The Plan tab](#the-plan-tab)
- [On-screen tracker](#on-screen-tracker)
- [Goal reached pop-up](#goal-reached-pop-up)
- [Saved plans](#saved-plans)
- [WOM tab (Wise Old Man)](#wom-tab-wise-old-man)
- [Settings](#settings)
- [Good to know](#good-to-know)
- [Planned updates](#planned-updates)
- [Updates](#updates)

## Making a plan

Click **New plan** at the bottom of the panel.

1. Tick the skills you want to train.
2. Choose a target level for each, and whether you train it **Active** or **AFK**.
3. Give your plan a name, or keep the one a quest, diary or template fills in.
4. Click **OK**. The plugin cuts your plan into small goals.

When you already have a plan, **New plan** first warns you that a new plan replaces your current one and the
progress of your current goals (completed goals stay). **Save plan first** saves your current plan, to use it again
later from **Saved plans**.

Skills at level 99 are not in the list.

![The New plan window](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/new-plan.png)

Quick choices at the top of the window:

| Button | What it does |
| --- | --- |
| **Quests** | Pick a quest or miniquest you have not done. Its skill requirements, including those of every quest you must do first, are filled in |
| **Diaries** | The same for an achievement diary (filter by Easy, Medium, Hard or Elite) |
| **Templates** | A ready-made plan: a base level for every skill, well-known quest unlocks (Barrows gloves, Song of the Elves, fairy rings, Ancient Magicks, Lunar spellbook, Piety and more), the quest cape, or every diary of a tier |
| **Every skill to 99** | Ticks every skill that is not 99 yet and sets its goal to level 99 |

You choose one quest, diary or template at a time, and it becomes your new progression plan: only the skills it needs
stay ticked. Choosing another one replaces it.

You can also start from the game: right-click a quest in the **quest list**, or an area in the **achievement diary
tab**, and choose **Plan levels**. The New plan window opens with that quest or diary already chosen.

Quests and diaries you have already done, or already have every level for, are left out. Ironmen get the extra
levels some diaries need for them (for example 47 Farming for the Falador Medium diary). With **Count stat boosts**
on, boostable requirements are lowered by what a common boost gives.

### How goals are cut

With the **Smart** goal size (the default), goals are big at low levels, where levels are quick, and get smaller as
levels take longer. Each goal gets a random size in a range:

| Goal starts at level | Goal size |
| --- | --- |
| 1 | 15 – 29 levels |
| 25 | 8 – 14 levels |
| 50 | 4 – 7 levels |
| 70 | 2 – 4 levels |
| 84 | 1 – 3 levels |
| 90 and up | 1 – 2 levels |

With the **Fixed** goal size every goal is 1 up to a number of levels you choose. The **Skill order** setting decides
which skill comes next: random, mostly low skills, or lowest first. The same skill never comes twice in a
row while another one is left.

## The Plan tab

**Current plan** – your plan's name, at the top. Right-click it to **Rename plan**.

Click the header of Plan progress, Skills in your plan, Upcoming goals or Completed to fold that part away, and click
it again to open it. The plugin remembers what you folded.

![A goal card, tracked like RuneLite's XP Tracker](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/goal-card.png)

**Current goals** – your open Active and AFK goal. Each card works like the XP Tracker:

- XP gained, XP left, XP/hr and actions left (you choose the four labels)
- a progress bar from your starting level to your target, in the skill's colour, with the time left in the middle
- the tracker pauses after a minute without XP (the bar turns darker; the time is a setting), and goes on as soon as
  you gain XP

Right-click a goal for:

| Option | What it does |
| --- | --- |
| **Pause / Resume** | Pauses or resumes this skill's tracker |
| **Reset /hr** | Starts this skill's XP per hour over |
| **Add to canvas / Remove from canvas** | Shows the goal on the game screen |
| **Replace with** | Swaps this goal with an upcoming goal of the same method (Active or AFK) |

**Plan progress** – how much of your whole plan is done, and about how long the rest will take at your usual XP per
hour. Skills you have not trained yet are named under it ("Not measured yet"), and the time counts only the skills it
knows ("About 2 days 4 hours for 4 of 13 skills"). The plugin remembers your XP per hour per skill between sessions
(only the last 10 hours of training count, so it follows when you switch to a faster method).

**Skills in your plan** – every skill of your plan with the level you want and a bar of how much of its XP is done.

**Upcoming goals** – the next goal of every skill, in two lists: Active and AFK. Each list shows the first five;
**Show more** shows the rest. **Drag** a goal up or down to change the order.

**Completed** – every goal you reached, with the date. Click the header to fold it away. Right-click a goal for
**Delete from history** or **Clear history**.

When every goal of your plan is reached you get the Plan completed pop-up. Make your next plan with **New plan**.

**Clear plan** (under New plan) deletes your plan and its open goals, after asking. Your completed goals stay.

## On-screen tracker

Right-click a skill with an open goal in the game's **skills tab** (or the goal in the panel) and choose **Add to
canvas**. The goal then shows on the game screen in the style of the XP Tracker's on-screen tracker: the skill icon,
two lines you choose (by default XP/hr and time to level) and a progress bar. After logging out the screen is empty
again.

![The on-screen tracker](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/on-screen.png)

## Goal reached pop-up

When you reach a goal, a short pop-up shows at the top of the game screen ("Goal reached! Mining level 30 achieved!"),
with a short fanfare. A bigger pop-up and a bigger fanfare follow when your whole plan is done. Each can be turned
off on its own (the fanfare with **Celebration sound**).

![The Goal reached pop-up](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/goal-reached.png)

## Saved plans

**Saved plans** (at the bottom of the panel) keeps plans to use again later:

- **Save current plan** – keep your plan, with what is left of your current goals, under a name
- **Use** – make a saved plan your plan again; levels you already have are skipped
- **Delete** – delete a saved plan

You can keep up to 100 saved plans, with names of up to 50 characters.

## WOM tab (Wise Old Man)

Off by default. Turn on **Wise Old Man** in the settings to get a WOM tab with:

- your account type, efficient hours played (EHP) and time to max
- **Nearest 99s**: the three skills closest to 99 (from your own levels)
- **XP gained per skill**: a chart of the XP gained in any skill over a day, week, month or year
- **Gained**: your overall XP gained per day, week, month and year
- a button to open your profile on wiseoldman.net

The data comes from [wiseoldman.net](https://wiseoldman.net). Your profile there is updated when you press Update on
the website, or when you log out if RuneLite's XP Updater plugin has Wise Old Man turned on.

## Settings

| Section | Setting | What it does |
| --- | --- | --- |
| – | Wise Old Man | Shows the WOM tab (sends your player name and IP address to wiseoldman.net) |
| Goals | Celebration sound | A short fanfare when you reach a goal, a bigger one when your plan is done (on by default) |
| Goals | Goal reached pop-up | The pop-up on the game screen when you reach a goal |
| Goals | Plan completed pop-up | The bigger pop-up when your whole plan is done |
| Goals | Goal size | Smart or Fixed (see above) |
| Goals | Levels per skill goal | The largest goal with the Fixed goal size |
| Goals | Skill order | Random, Mostly low or Lowest first |
| Goals | Plan levels menu option | The Plan levels option in the quest list and achievement diary tab |
| Plan tab | Show plan progress | Shows or hides Plan progress |
| Plan tab | Show skills in your plan | Shows or hides Skills in your plan |
| Plan tab | Show upcoming goals | Shows or hides Upcoming goals |
| Plan tab | Show completed goals | Shows or hides Completed |
| Tracker | Pause tracking after | Minutes without XP before a tracker pauses (default 1, 0 = never) |
| Tracker | Pause on logout | Pauses every tracker when you log out |
| Tracker | Info labels (4) | What the goal cards show |
| Tracker | Progress bar label | What the middle of the bar shows |
| Tracker | Show intermediate level markers | A mark in the bar at every level in between |
| Overlay | Add skill tab canvas menu option | The Add to canvas option in the skills tab |
| Overlay | On-screen tracker display mode (top / bottom) | The two lines of the on-screen tracker |
| Experimental | Count stat boosts | Quest and diary goals: lower boostable requirements by a common boost |

## Good to know

- Goals, plans, saved plans and remembered XP rates are saved per account and game mode.
- Each goal has its own XP tracker, apart from RuneLite's XP Tracker: **Reset /hr** on a goal resets only that goal's
  numbers. Its counts (XP gained, actions, time) are kept per account, so they go on after RuneLite is started again.
  An action is one XP drop, so for a few skills **Actions left** can differ from RuneLite's XP Tracker.
- The quest and diary requirements come from the [Quest Helper](https://github.com/Zoinkwiz/quest-helper) plugin
  (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Planned updates

Ideas for the next version. Nothing here is promised.

- A pop-up when you have every level for a quest or diary in your plan.
- Goals past level 99 and XP goals (up to 200M XP, or "gain 300k Attack XP").
- Quick start in the empty panel: buttons for a base level, a quest unlock or your own plan.
- Fewer settings in view: rarely used ones in a closed "Advanced" section.
- A short GIF in this README of reaching a goal.
- A History tab with completed and replaced plans.

## Updates

### 1.0.0

- First version.
