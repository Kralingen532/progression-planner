# Progression Planner

A RuneLite plugin that turns a big skilling plan into small goals you can actually finish.

Tell it where you want to be, for example 70 Mining, 60 Fishing and 55 Agility, or everything you need for a certain
quest like Recipe for Disaster. The plugin cuts that into small goals of a few levels each, keeps **one Active and
one AFK goal** open at a time, and tracks each of them like RuneLite's XP Tracker. Reach a goal and the next one
starts on its own.

![The Plan tab with the plan overview, an Active and an AFK goal and upcoming goals](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/plan-tab.png)

## Contents

- [Making a plan](#making-a-plan)
- [The Plan tab](#the-plan-tab)
- [Checkpoints](#checkpoints)
- [History tab](#history-tab)
- [On-screen tracker](#on-screen-tracker)
- [Goal reached pop-up](#goal-reached-pop-up)
- [Saved plans](#saved-plans)
- [WOM tab (Wise Old Man)](#wom-tab-wise-old-man)
- [Settings](#settings)
- [Good to know](#good-to-know)
- [Updates](#updates)

## Making a plan

Without a plan, the Plan tab offers a quick start: **Base level for every skill**, **Templates**, **Levels for a
quest**, **Levels for a diary** or **My own plan**. Later you make a new plan with **Plan menu → New plan** at the
bottom of the panel.

1. Tick the skills you want to train.
2. Choose a target level for each, and whether you train it **Active** or **AFK**.
3. Give your plan a name, or keep the one a quest, diary or template fills in.
4. Click **OK**. The plugin cuts your plan into small goals.

When you already have a plan, **New plan** first warns you that a new plan replaces your current one and the
progress of your current goals (goals you reached stay in the History tab). **Save plan first** saves your current plan, to use it again
later from **Saved plans**.

Skills at level 99 are not in the list.

![The New plan window](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/new-plan.png)

Quick choices at the top of the window:

| Button | What it does |
| --- | --- |
| **Quests** | Tick one or more quests or miniquests you have not done. Their skill requirements, including those of every quest you must do first, are filled in together |
| **Diaries** | The same for achievement diaries (filter by Easy, Medium, Hard or Elite) |
| **Templates** | A ready-made plan: a base level for every skill, well-known quest unlocks (Barrows gloves, Song of the Elves, fairy rings, Ancient Magicks, Lunar spellbook, Piety and more), the quest cape, or every diary of a tier |
| **Every skill to 99** | Ticks every skill that is not 99 yet and sets its goal to level 99 |

The quests and diaries you tick together become your new progression plan, for example Regicide and Lunar Diplomacy
with a diary: only the skills they need stay ticked, each at the highest level one of them needs. A template, or
**Every skill to 99**, is a plan on its own and replaces what you ticked.

You can also start from the game: right-click a quest in the **quest list**, or an area in the **achievement diary
tab**, and choose **Plan levels**. The New plan window opens with that quest or diary already chosen.

Quests and diaries you have already done, or already have every level for, are left out. Ironmen get the extra
levels some diaries need for them (for example 47 Farming for the Falador Medium diary). With **Count stat boosts**
on, boostable requirements are lowered by what a common boost gives.

### How goals are cut

With the **Smart** goal size (the default), goals are big at low levels, where levels are quick, and smaller as levels
take longer: from 15 – 29 levels at level 1 down to 1 – 2 levels from level 90. With the **Fixed** goal size every
goal is a random size from 1 up to a number of levels you choose (up to 98, so one goal can be 1 to 99).

The **Goals** setting decides what a goal is:

- **Levels** (the default): whole levels, such as "Mining 50 → 52".
- **XP**: an amount of XP, such as "Mining +100k XP". XP goals get bigger as you get higher: about 20k at level 10,
  100k at level 50, 300k at level 80 and 400k at level 95 (with the Fixed goal size: the XP of the levels you chose).
  The last one ends exactly at the level you want.
- **Mixed**: XP goals and level goals mixed, about half of each.
- **From level**: level goals up to a level you choose (*XP goals from level*, 70 by default), XP goals from there.

The **Skill order** setting decides which skill comes next: random, mostly low skills, or lowest first. The same skill
never comes twice in a row while another one is left.

In a plan made from quests or diaries, **Checkpoint focus** makes the skills of the next checkpoint come up more
often, starting with the quests you have to do first. Such a goal ends at the level that checkpoint needs. Other skills
of the plan still come up in between. Light (the default) leans a little toward the checkpoint, Strong a lot, Off not
at all. Changing the setting puts your upcoming goals in a new order; your current goals stay.

## The Plan tab

The parts below are shown top to bottom in this order at first. Drag a part's title (such as **Overview**) up or down
to put it somewhere else; an orange line shows where it goes. Right-click a title and choose **Reset panel order** to
put them back. Clicking a title still folds the part.

**Current plan** – your plan's name, at the top. Right-click it to **Edit plan** or **Rename plan**.

**Edit plan** (also in the **Plan menu**) opens your plan with its skills ticked: change a level or the method, tick a
skill to add it, or untick one to take it out. What you reached stays, and so do your current goals unless their
skill was taken out, moved to the other method, or now goes past the new level. The upcoming goals are made again
from your levels now.

**Overview** – in place of Plan progress (setting *Plan overview*):

- **Compact** (the default): how much of the plan is done, three tiles with the levels gained, goals reached and skills
  done, the training time left and the next [checkpoint](#checkpoints).
- **Extended**: also the start date, the **Finish date** and the next three checkpoints.
- **Off**: the plain Plan progress below.

**Finish date** is the date you are likely done: the training time left, at the hours you train per day. The
plugin measures that itself: the time a skill's tracker runs (not paused), per day, over the last 14 whole days; days
you don't play count as 0. It is known after 3 whole days.

**Recently reached** – the last three goals you reached in your plan (and quests or diaries done), newest first. It can
be turned off with *Show recently reached*.

Click the header of Overview, Plan progress, Recently reached, Skills in your plan or Upcoming goals to fold that part away, and click it
again to open it. The plugin remembers what you folded.

![A goal card, tracked like RuneLite's XP Tracker](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/goal-card.png)

**Current goals** – your open Active and AFK goal. Each card works like the XP Tracker:

- XP gained, XP left, XP/hr and actions left (you choose the four labels)
- a progress bar from your starting level to your target, in the skill's colour, with the time left in the middle
  (to the second, or rounded to whole hours or days with the *Time left* setting); hover over it for the exact XP
- the tracker pauses after a minute without XP (the bar turns darker; the time is a setting), and goes on as soon as
  you gain XP

Right-click a goal for:

| Option | What it does |
| --- | --- |
| **Pause / Resume** | Pauses or resumes this skill's tracker |
| **Reset /hr** | Starts this skill's XP per hour over |
| **Add to canvas / Remove from canvas** | Shows the goal on the game screen |
| **Replace with** | Swaps this goal with an upcoming goal of the same method (Active or AFK) |
| **Switch to AFK / Switch to Active** | Trains this skill the other way from now on, with all its goals |

**Plan progress** (with *Plan overview* Off; otherwise part of Overview) – how much of your whole plan is done, in
**Levels** or **XP** (click to switch), and about how
many hours of training the rest takes at your usual XP per hour (only XP gained while the skill was one of your
current goals counts) (hours you play, not days on the calendar). Skills you have not trained yet are named under it ("Not measured
yet"). The plugin remembers your XP per hour per skill between sessions (older training counts less and less, so it
follows when you switch to a faster method).

**Skills in your plan** – every skill of your plan from the level it started at to the level you want ("Mining
40 → 70"), with a bar of how much of that XP is done.

**Upcoming goals** – the next goal of every skill, in two lists: Active and AFK. Each list shows the first three (a
setting, from 1 up to all); **Show more** shows the rest. **Drag** a goal up or down to change the order, or
right-click it to switch its skill to the other list.

When every goal of your plan is reached you get the Plan completed pop-up. Make your next plan with **Plan menu → New
plan**. **Plan menu → Clear plan** deletes your plan and its open goals, after asking; goals you reached stay in the History tab.

## Checkpoints

A plan made from a quest, diary or template remembers them. Its checkpoints are those quests and diaries, plus every
quest still to do before them, as far back as the chain goes. For each one the plugin shows:

- **levels ready** – you have every level it needs
- **blocked** – the levels are there, but first a quest, a combat level or quest points are needed (hover to see
  which)
- **N skills left** – levels still to train (hover for which)

At most three are shown, what you can do now first. Hover over a goal's name to see which of them it counts toward.
With the **Levels ready pop-up** setting on, a pop-up shows when a level-up gives you every level for one of them.

Checkpoints look at levels, quests, combat level and quest points – not at items.

![The Extended overview with the next checkpoints](https://raw.githubusercontent.com/Kralingen532/progression-planner/master/docs/overview.png)

## History tab

Your plans per year, newest first: the one you are working on, completed plans (✔) and plans you replaced or cleared,
each with its dates, the goals reached and the levels gained. Click a plan to see its goals. Goals from before the
History tab are under "Earlier goals". The total is at the bottom. Right-click a plan or a goal for **Delete from
history** or **Clear history**. A plan in which you reached nothing is not kept.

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

**Plan menu** at the bottom of the panel:

- **Save current plan** – keep your plan, with what is left of your current goals, under a name
- **Saved plans** – **Use** a saved plan again (levels you already have are skipped) or **Delete** it.
  **Copy code** puts a code of the selected plan on the clipboard to share it: its levels, methods and quests, not your
  progress. **Import code** saves a plan from such a code; its goals start at your own levels.

You can keep up to 100 saved plans, with names of up to 50 characters.

## WOM tab (Wise Old Man)

Off by default. Turn on **Wise Old Man** in the settings to get a WOM tab with:

- your account type, efficient hours played (EHP) and time to max
- **Nearest 99s**: the three skills closest to 99 (from your own levels)
- **XP gained per skill**: a chart of the XP gained in any skill over a day, week, month, 3 months or year, or the
  last number of days you choose (**Custom...**)
- **Gained**: your overall XP gained per day, week, month and year
- when the data was loaded, with a **Refresh** button (at most once every 15 seconds); data older than ten minutes
  is loaded again when you open the tab
- a button to open your profile on wiseoldman.net

The data comes from [wiseoldman.net](https://wiseoldman.net). Your profile there is updated when you press Update on
the website, or when you log out if RuneLite's XP Updater plugin has Wise Old Man turned on.

## Settings

| Section | Setting | What it does |
| --- | --- | --- |
| – | Wise Old Man | Shows the WOM tab (sends your player name and IP address to wiseoldman.net) |
| Goals | Goal reached pop-up | The pop-up on the game screen when you reach a goal |
| Goals | Plan completed pop-up | The bigger pop-up when your whole plan is done |
| Goals | Levels ready pop-up | A pop-up when you get every level for a quest or diary of your plan (off by default) |
| Goals | Celebration sound | A short fanfare when you reach a goal, a bigger one when your plan is done |
| Goals | Goal size | Smart or Fixed (see above) |
| Goals | Levels per skill goal | The largest goal with the Fixed goal size (up to 98); does nothing with Smart |
| Goals | Goals | Levels, XP, Mixed or From level (see above) |
| Goals | XP goals from level | With Goals set to From level: the level XP goals start at (default 70) |
| Goals | Skill order | Random, Mostly low or Lowest first |
| Goals | Checkpoint focus | Off, Light or Strong: how often the next goal trains toward the next checkpoint (see above) |
| Goals | Plan levels menu option | The Plan levels option in the quest list and achievement diary tab |
| Panel | Plan overview | Off, Compact or Extended (see above) |
| Panel | Show plan progress | Plan progress (with Plan overview Off), or the training time left in Overview |
| Panel | Show recently reached | Shows or hides the Recently reached part |
| Panel | Show skills in your plan / upcoming goals | Shows or hides that part |
| Panel | Upcoming goals shown | How many upcoming goals each list shows before Show more |
| Panel | Show History tab | Shows or hides the History tab |
| Tracker | Pause tracking after | Minutes without XP before a tracker pauses (default 1, 0 = never) |
| Tracker | Pause on logout | Pauses every tracker when you log out |
| Tracker | Top left / Top right / Bottom left / Bottom right | What the goal cards show in each corner |
| Tracker | Bar label | What the middle of a goal card's progress bar shows |
| Tracker | Time left | Exact (like the XP Tracker) or Rounded to whole hours or days |
| Tracker | Show intermediate level markers | A mark in the bar at every level in between |
| Overlay | Add skill tab canvas menu option | The Add to canvas option in the skills tab |
| Overlay | Top line / Bottom line | What a goal on the game screen shows on each line |
| Experimental | Count stat boosts | Quest and diary plans: plan a boostable level minus a common boost |

## Good to know

- Goals, plans, saved plans, the history and remembered XP rates are saved per account and game mode.
- Each goal has its own XP tracker, apart from RuneLite's XP Tracker: **Reset /hr** on a goal resets only that goal's
  numbers. Its counts (XP gained, actions, time) are kept per account, so they go on after RuneLite is started again.
  An action is one XP drop, so for a few skills **Actions left** can differ from RuneLite's XP Tracker.
- The quest and diary requirements come from the [Quest Helper](https://github.com/Zoinkwiz/quest-helper) plugin
  (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## Updates

### 1.1.3

Fixed:

- Upcoming goals you already reached elsewhere (on mobile, say) no longer stay in the list as still to do.

### 1.1.2

Fixed:

- The XP tracker only tracks the skills of your current goals, so a bit of XP now and then in another skill no longer
  pulls its XP/hr down and moves the Finish date. That XP still counts for your levels and your plan.

### 1.1.1

New:

- **Finish date** in the Extended overview: the date you are likely done, from the training time left and how
  long you train per day (measured by the plugin over the last 14 days).
- **Recently reached** is a part of its own (fold it, drag it, or turn it off in the settings), with the last three
  goals you reached.

### 1.1.0

New:

- **XP goals**: goals as an amount of XP ("Mining +100k XP"), only XP, mixed with level goals, or from a level on
  (setting *Goals*).
- **Edit plan**: change levels, methods or skills of your plan without starting over; what you reached stays.
- **Quests** and **Diaries** in the New plan window: tick several at once and plan for all of them together.
- **Saved plans**: share a plan with **Copy code** and **Import code**.
- **Overview** in place of Plan progress: Compact (progress, tiles with levels gained, goals and skills done, training
  time left, next checkpoint, last thing reached) or Extended (also start date, three checkpoints, three things
  reached). Can be turned off.
- **Checkpoints**: a plan made from a quest, diary or template shows which of them (and of the quests before them)
  have their levels ready, how many skills are left, or what has to be done first. Optional pop-up when a level-up
  gives you every level for one.
- **History tab**: your plans per year, completed or replaced, with their goals and the levels gained. The Completed
  list moved here.
- **Quick start** when you have no plan, and one **Plan menu** at the bottom of the panel.
- **Levels / XP switch** for plan progress.
- **Checkpoint focus**: in a quest or diary plan, the skills of the next checkpoint come up more often (prequests
  first), and such a goal ends at the level it needs. Off, Light or Strong.
- **Move the parts of the Plan tab**: drag a title (Current plan, Current goals, Overview, Skills in your plan,
  Upcoming goals) up or down. Right-click a title to reset the order.
- **Switch to AFK / Active**: right-click a goal or an upcoming goal to train that skill the other way from now on.
- **Skills in your plan** shows where each skill started and where it goes ("Mining 40 → 70").
- Hover over a goal's progress bar for its XP, or over its name for the quests and diaries it counts toward.
- New settings: Upcoming goals shown (default 3), Time left (exact or rounded), Plan overview, Levels ready pop-up.
  "Levels per skill goal" now goes up to 98.
- WOM tab: XP gained per skill over 3 months, or the last number of days you choose; when the data was loaded, and a
  **Refresh** button.
- The quest list says so when nothing matches your search.

Fixed:

- Clearer setting descriptions, and shorter setting names that are no longer cut off.
- Labels and long values on the goal cards (such as "XP Gained: 260.5k") are no longer cut off.
- The plan's time estimate is shown in hours of training ("Training left: 166 hours"), so it no longer reads as days
  on the calendar, and it is rounded, so it no longer changes all the time.
- A started quest that must be finished first no longer counts as done; its levels stay in the plan.
- WOM tab: switching accounts while data is loading now loads the new account's data, and after "too many requests"
  it waits a minute before asking Wise Old Man again.
- Importing a shared plan whose levels you already all have no longer fails.
- Saving when RuneLite closes or the plugin is turned off is safer.

### 1.0.0

- First version.
