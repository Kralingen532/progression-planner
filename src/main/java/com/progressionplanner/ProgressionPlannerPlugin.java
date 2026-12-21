package com.progressionplanner;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Named;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Skill;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;

/**
 * The plugin itself: listens to RuneLite events and passes them on.
 * - DataStore saves and loads everything
 * - GoalEngine keeps the active goals of your plan filled and tracks their XP and rate
 * - Plan cuts the levels you want into small goals, one active and one AFK goal at a time
 * - WomController and WiseOldMan load the data for the WOM tab
 *
 * Goals are only changed on the client thread. Clicks in the panel are passed on with clientThread.invokeLater,
 * so a click and an XP drop can never change the goals at the same time.
 */
@Slf4j
@PluginDescriptor(
	name = "Progression Planner",
	description = "Turn big skilling plans into small, trackable goals",
	tags = {"goals", "goal", "planner", "xp", "skilling", "leveling", "tracker", "progress", "quests", "diaries"}
)
public class ProgressionPlannerPlugin extends Plugin
{
	static final String DISPLAY_NAME = "Progression Planner";
	// The version the one-time "updated" message in the chat is about: shown once to everyone who used an earlier
	// version (change it together with UPDATE_MESSAGE for every release that should announce itself)
	static final String VERSION = "1.1.2";
	private static final String UPDATE_MESSAGE = "Progression Planner is updated to 1.1.2: XP/hr now only counts "
		+ "the skills of your current goals, so the Finish date stays steady. See its support page for more.";

	// Never rename this: all saved goals and settings are stored under this group
	// The plugin started as "Goal Ladder": the saved settings and goals stay under this name
	static final String CONFIG_GROUP = "goalladder";

	// Goals, the XP tracker counts and the remembered XP rates are saved about every 30 seconds while playing (only
	// when something changed), and always when logging out, when the plugin stops and when RuneLite is closed
	private static final int SAVE_TICKS = 50;
	private static final String WOM_KEY = "wiseOldMan";

	// A test run (./gradlew run) shows the "updated" message every time but does not mark it as seen, so testing a
	// release does not use up the message that the Plugin Hub version shows
	@Inject
	@Named("developerMode")
	private boolean developerMode;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ProgressionPlannerConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private GoalOverlay overlay;

	@Inject
	private CompletionPopup popup;

	@Inject
	private SkillIconManager skillIconManager;

	@Inject
	private SpriteManager spriteManager;

	// The game's quest icon, for quests among the checkpoints; null until the game has loaded it
	private volatile java.awt.image.BufferedImage questIcon;
	// The game's green achievement diary icon (the quest tab's diary button), for diaries among the checkpoints
	private volatile java.awt.image.BufferedImage diaryIcon;
	// Sprite of that diary icon (RuneLite's former SpriteID.TAB_QUESTS_GREEN_ACHIEVEMENT_DIARIES)
	private static final int DIARY_SPRITE = 1299;

	@Inject
	private Gson gson;

	@Inject
	private OkHttpClient okHttpClient;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private AudioPlayer audioPlayer;


	// XP of every skill and its XP Tracker style session; not saved
	private final Map<Skill, Integer> skillXp = new ConcurrentHashMap<>();
	// Which quests and diaries are done, and the "Plan levels" menu option
	private QuestProgress questProgress;
	private final Map<Skill, SkillSession> sessions = new ConcurrentHashMap<>();
	// What the last save of the XP tracker counts wrote, so an unchanged save is skipped
	private String savedSessions;
	// Usual XP per hour per skill, remembered between sessions, and what of each session it has counted so far
	// Time trained per day, for the "Finish date"
	private final PlayTime playTime = new PlayTime();
	private final RateMemory rates = new RateMemory();
	private final Map<Skill, long[]> counted = new ConcurrentHashMap<>();
	// Skills whose goal is on the game screen ("Add to canvas"); not saved, so after logging out it is off again
	private final Set<Skill> canvasSkills = ConcurrentHashMap.newKeySet();
	// Copy of the goals on the game screen for the overlay, replaced whenever the panel is refreshed
	private volatile List<Goal> overlayGoals = List.of();

	private DataStore store;
	private GoalEngine goals;
	private ProgressionPlannerPanel panel;
	private CelebrationSound sound;
	private NavigationButton navButton;

	// The WOM tab: the player's name and the data loaded from Wise Old Man
	private WomController wom;
	// The other parts of the Plan tab that are folded away
	private final Set<String> collapsed = ConcurrentHashMap.newKeySet();
	// Counts starts and stops, so saving after a stop does not empty the data of a new start
	private volatile int runs;
	// Whether to say in the chat, at the next login, that the plugin was updated
	private volatile boolean updateNotice;
	// The order of the parts of the Plan tab
	private volatile List<String> partOrder = new ArrayList<>(GoalsView.PARTS);
	// Plan progress in levels instead of XP (the Levels / XP switch)
	private volatile boolean progressInLevels;
	// The plan as last copied for the panel (see GoalEngine.fill), for saving it from the panel's thread
	private volatile Plan planSnapshot;
	// Which quests and diaries are done (and quest points), last read from the game, for the checkpoints; null
	// before the first read after logging in
	private volatile Requirements.Progress planProgress;
	// The plan's quests and diaries whose levels are all there, for the "Levels ready" pop-up (it shows when one is
	// added); null until worked out once after logging in or a new plan, so nothing pops up for what was ready already
	private Set<String> levelsMet;
	// The checkpoints last worked out, and what they were worked out from (see checkpoints(Plan))
	private volatile List<Checkpoints.Checkpoint> checkpointCache = List.of();
	private volatile String checkpointKey = "";

	private int ticks;
	private long lastTickMillis;
	private boolean wasRunning;
	private volatile boolean pendingSync;
	private volatile boolean panelDirty;

	@Provides
	ProgressionPlannerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ProgressionPlannerConfig.class);
	}

	@Override
	protected void startUp()
	{
		runs++;
		store = new DataStore(configManager, gson, CONFIG_GROUP);
		goals = new GoalEngine(store, skillXp);
		goals.setOnReached(this::celebrate);
		questProgress = new QuestProgress(client, clientThread, config, skillXp, (item, progress) ->
		{
			if (panel != null)
			{
				clientToolbar.openPanel(navButton);
				panel.planFor(item, progress);
			}
		});
		sound = new CelebrationSound(audioPlayer, executor);
		// The quest icon of the game's quest tab, small, for the checkpoints in the Plan tab
		spriteManager.getSpriteAsync(SpriteID.SideiconsInterface.QUESTS, 0, image ->
		{
			questIcon = image == null ? null : ImageUtil.resizeImage(image, 14, 14);
			refreshPanel();
		});
		spriteManager.getSpriteAsync(DIARY_SPRITE, 0, image ->
		{
			diaryIcon = image == null ? null : ImageUtil.resizeImage(image, 14, 14);
			refreshPanel();
		});
		wom = new WomController(okHttpClient, gson, clientThread, config::wiseOldMan, this::refreshPanel);

		// Someone who used an earlier version gets the "updated" message once; a new user does not
		updateNotice = developerMode || store.updateNoticeDue(VERSION);
		store.migrate();
		collapsed.addAll(store.loadCollapsed());
		partOrder = store.loadPartOrder();
		progressInLevels = store.loadProgressInLevels();
		goals.load();
		rates.load(store.loadRates());
		playTime.load(store.loadPlayTime());
		loadSessions();

		panel = new ProgressionPlannerPanel(this, skillIconManager);
		navButton = NavigationButton.builder()
			.tooltip(DISPLAY_NAME)
			.icon(ImageUtil.loadImageResource(ProgressionPlannerPlugin.class, "panel_icon.png"))
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
		overlayManager.add(popup);
		refreshPanel();

		if (client.getGameState() == GameState.LOGGED_IN)
		{
			pendingSync = true;
		}
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
		overlayManager.remove(popup);
		sound.stop();
		overlayGoals = List.of();
		planSnapshot = null;
		navButton = null;
		panel = null;
		wom.clear();
		canvasSkills.clear();
		// The goals, rates and trackers are changed on the client thread, so they are saved and emptied there too
		// (never while a game tick changes them). If the plugin is started again before that runs, the new start
		// keeps its data: only the save happens then.
		GoalEngine stopped = goals;
		int run = ++runs;
		clientThread.invoke(() ->
		{
			stopped.flush();
			saveRates();
			saveSessions();
			if (run == runs)
			{
				stopped.clear();
				rates.load(null);
				playTime.load(null);
				counted.clear();
				skillXp.clear();
				sessions.clear();
			}
		});
	}

	// ------------------------------------------------------------------ events

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			pendingSync = true;
			if (updateNotice)
			{
				updateNotice = false;
				chatMessageManager.queue(QueuedMessage.builder()
					.type(ChatMessageType.GAMEMESSAGE)
					.runeLiteFormattedMessage(ColorUtil.wrapWithColorTag(UPDATE_MESSAGE, java.awt.Color.RED))
					.build());
				if (!developerMode)
				{
					store.saveSeenVersion(VERSION);
				}
			}
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			if (config.pauseOnLogout())
			{
				sessions.values().forEach(session -> session.setLoggedOut(true));
			}
			lastTickMillis = 0;
			// After logging out the overlay is off again
			canvasSkills.clear();
			popup.clear();
			goals.flush();
			saveRates();
			saveSessions();
			skillXp.clear();
			questProgress.forget();
			planProgress = null;
			levelsMet = null;
			goals.setSynced(false);
			refreshPanel();
		}
	}

	/**
	 * RuneLite is closing (also while logged in, when there is no logout): save everything once more. RuneLite writes
	 * its settings to disk after the plugins had their turn. The goals, rates and trackers are changed on the client
	 * thread, so they are saved there too (never while a game tick changes them); RuneLite waits for it.
	 */
	@Subscribe
	public void onClientShutdown(ClientShutdown event)
	{
		java.util.concurrent.CompletableFuture<Void> saved = new java.util.concurrent.CompletableFuture<>();
		clientThread.invoke(() ->
		{
			try
			{
				goals.flush();
				saveRates();
				saveSessions();
			}
			finally
			{
				saved.complete(null);
			}
		});
		event.waitFor(saved);
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		// Nothing is saved here: RuneLite already points at the new account, so a save would put the old account's
		// data in the new one. The old account's data was saved when it logged out.
		goals.load();
		rates.load(store.loadRates());
		playTime.load(store.loadPlayTime());
		counted.clear();
		// The XP tracker counts of this account (the other account's were saved when it logged out)
		loadSessions();
		canvasSkills.clear();
		planProgress = null;
		levelsMet = null;
		goals.setSynced(false);
		pendingSync = client.getGameState() == GameState.LOGGED_IN;
		refreshPanel();
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		ticks++;

		if (pendingSync)
		{
			pendingSync = false;
			syncFromClient();
			// Which quests and diaries are done, for the Plan levels menu option and the checkpoints
			loadProgress(progress ->
			{
			});
			levelsMet = null;
			checkLevelsReady();
		}

		wom.setPlayer(client.getLocalPlayer() == null ? null : client.getLocalPlayer().getName());

		// XP Tracker style: every skill's time counts per tick, unless it is paused
		long now = System.currentTimeMillis();
		if (lastTickMillis > 0)
		{
			long delta = now - lastTickMillis;
			long pause = pauseMillis();
			boolean[] training = {false};
			sessions.forEach((skill, session) ->
			{
				// Time and rates only for the skills of the current goals (see onStatChanged)
				if (!tracked(skill))
				{
					return;
				}
				session.tick(delta, now, pause);
				remember(skill, session);
				training[0] |= !session.paused(now, pause);
			});
			// Time trained today (a goal's tracker running), for the "Finish date"; a long gap (the client was
			// frozen or asleep) does not count
			if (training[0] && delta < 10_000)
			{
				playTime.add(java.time.LocalDate.now().toEpochDay(), delta);
			}
		}
		lastTickMillis = now;

		if (ticks % SAVE_TICKS == 0)
		{
			goals.saveIfDirty();
			saveSessions();
			saveRates();
		}

		// Exactly on the game ticks, like the XP Tracker: while a goal's skill is being trained its rate and time
		// left change every tick, so the panel is refreshed every tick (it only rebuilds when the text changed), and
		// once more when the last one pauses, so "Paused" shows up. Otherwise on the tick after something changed.
		boolean running = anyGoalRunning(now);
		if (running || wasRunning)
		{
			panelDirty = true;
		}
		wasRunning = running;
		if (panelDirty)
		{
			panelDirty = false;
			refreshPanel();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		if (skill == Skill.OVERALL)
		{
			return;
		}

		int xp = event.getXp();
		Integer before = skillXp.put(skill, xp);
		// Only the skills of the current goals are tracked: a little XP now and then in another skill (Hitpoints
		// while questing, say) would pull its XP/hr down and with it the Finish date. Other skills only follow
		// the XP, so nothing they gained meanwhile counts when they become a goal
		if (tracked(skill))
		{
			session(skill).onXp(xp, System.currentTimeMillis());
		}
		else
		{
			session(skill).follow(xp);
		}
		goals.onXp(skill, xp);
		panelDirty = true;
		if (before != null && Experience.getLevelForXp(xp) > Experience.getLevelForXp(Math.max(0, before)))
		{
			checkLevelsReady();
		}
	}

	/**
	 * A quest or diary completed (or a quest point gained): read again which are done, for the checkpoints.
	 */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() == ChatMessageType.GAMEMESSAGE && completesQuestOrDiary(event.getMessage())
			&& goals.plan() != null && !goals.plan().sources.isEmpty())
		{
			readPlanProgress();
		}
	}

	/**
	 * The game's message for a quest, miniquest or achievement diary completed ("Congratulations, you've completed a
	 * quest: …", "Congratulations! You have completed all of the easy tasks in the … area."); not a level-up.
	 */
	static boolean completesQuestOrDiary(String message)
	{
		if (message == null)
		{
			return false;
		}
		String text = message.toLowerCase(java.util.Locale.ROOT);
		return text.contains("completed a quest") || text.contains("completed a miniquest")
			|| text.contains("completed all of the") && text.contains("tasks");
	}

	/**
	 * The "Levels ready" pop-up: when a level-up gives every level for a quest or diary of the plan. The first time
	 * after logging in (or a new plan) it only notes what is ready already.
	 */
	private void checkLevelsReady()
	{
		Plan plan = goals.plan();
		if (plan == null || plan.sources.isEmpty())
		{
			levelsMet = null;
			return;
		}
		if (skillXp.isEmpty())
		{
			// Levels not known (logged out): nothing to compare
			return;
		}
		List<Checkpoints.Checkpoint> all = checkpoints(plan);
		Set<String> now = new java.util.HashSet<>(Checkpoints.levelsMet(all));
		Set<String> before = levelsMet;
		levelsMet = now;
		if (before == null || !config.levelsReadyPopup())
		{
			return;
		}
		List<String> ready = new ArrayList<>();
		for (Checkpoints.Checkpoint checkpoint : all)
		{
			if (now.contains(checkpoint.item.key) && !before.contains(checkpoint.item.key))
			{
				ready.add(checkpoint.name());
			}
		}
		// One pop-up, also when one level-up readies several quests at once
		if (!ready.isEmpty())
		{
			popup.show("Levels ready!", ready.size() == 1 ? "You have every level for " + ready.get(0) + "."
				: "You have every level for " + ready.size() + " quests and diaries of your plan.", null, false);
			if (config.celebrationSound())
			{
				sound.play(CelebrationSound.GOAL, CelebrationSound.VOLUME);
			}
		}
	}

	/**
	 * The plan's checkpoints now, worked out again only when something they depend on changed: the plan's quests and
	 * diaries, a level, what was read from the game, or the boost setting. Not every game tick.
	 */
	private List<Checkpoints.Checkpoint> checkpoints(Plan plan)
	{
		Checkpoints.Player player = player();
		StringBuilder key = new StringBuilder();
		key.append(plan.sources).append('|').append(System.identityHashCode(player.progress)).append('|')
			.append(player.questPoints).append('|').append(player.boosts).append('|');
		for (Skill skill : Skill.values())
		{
			key.append(player.level(skill)).append(',');
		}
		String now = key.toString();
		if (!now.equals(checkpointKey))
		{
			checkpointCache = Checkpoints.of(plan.sources, player);
			checkpointKey = now;
		}
		return checkpointCache;
	}

	/**
	 * What the checkpoints are judged by: levels, the quests and diaries done, quest points and the boost setting.
	 */
	private Checkpoints.Player player()
	{
		Checkpoints.Player player = new Checkpoints.Player();
		player.skillXp.putAll(skillXp);
		Requirements.Progress progress = planProgress;
		player.progress = progress;
		player.questPoints = progress == null ? -1 : progress.questPoints;
		player.boosts = config.questBoosts();
		return player;
	}

	/**
	 * Like the XP Tracker: right-click a skill in the skills tab to add its goal to the game screen or remove it.
	 * Only for skills that have an open goal.
	 */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (config.questMenu())
		{
			questProgress.addMenuEntries(event);
		}
		if (!config.canvasMenu() || WidgetUtil.componentToInterface(event.getActionParam1()) != InterfaceID.STATS
			|| !event.getOption().startsWith("View"))
		{
			return;
		}
		String target = event.getTarget().replaceAll("<[^>]*>", "").trim();
		for (Goal goal : goals.active())
		{
			Skill skill = goal.skill;
			if (skill != null && target.startsWith(skill.getName()))
			{
				client.createMenuEntry(-1)
					.setOption(onCanvas(skill) ? "Remove from canvas" : "Add to canvas")
					.setTarget(event.getTarget())
					.setType(MenuAction.RUNELITE)
					.onClick(entry -> toggleCanvas(skill));
				return;
			}
		}
	}

	/**
	 * Adds a skill's goal to the game screen, or removes it.
	 */
	void toggleCanvas(Skill skill)
	{
		if (!canvasSkills.remove(skill))
		{
			canvasSkills.add(skill);
		}
		refreshPanel();
	}

	boolean onCanvas(Skill skill)
	{
		return skill != null && canvasSkills.contains(skill);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		// The plugin's own saved data (goals, plan, rates) is in the same group: saving it needs no panel refresh
		if (!CONFIG_GROUP.equals(event.getGroup()) || DataStore.isDataKey(event.getKey()))
		{
			return;
		}

		if (WOM_KEY.equals(event.getKey()))
		{
			wom.enabledChanged();
		}
		if (ProgressionPlannerConfig.CHECKPOINT_FOCUS_KEY.equals(event.getKey()))
		{
			onClientThread(this::refocus);
		}
		refreshPanel();
	}

	// ------------------------------------------------------------------ actions from the panel: goals

	/**
	 * Swaps an open goal with an upcoming goal.
	 */
	void replaceGoal(String id, Plan.Step step)
	{
		onClientThread(() -> goals.replaceWith(id, step));
	}

	/**
	 * Trains a skill of the plan the other way from now on (Active or AFK).
	 */
	void switchMethod(Skill skill, String method)
	{
		onClientThread(() -> goals.switchMethod(skill, method));
	}

	/**
	 * Deletes a plan from the History tab, with the goals reached in it.
	 */
	void removePlanFromHistory(long startedAt, long endedAt)
	{
		onClientThread(() -> goals.removeFromHistory(startedAt, endedAt));
	}

	void removeGoal(String id)
	{
		onClientThread(() -> goals.remove(id));
	}

	/**
	 * Deletes the plan and its open goals; completed goals stay.
	 */
	void clearPlan()
	{
		onClientThread(() -> goals.setPlan(null));
	}

	void clearHistory()
	{
		onClientThread(goals::clearHistory);
	}

	/**
	 * Folds a part of the Plan tab away, or opens it again ("progress", "skills" or "upcoming").
	 */
	/**
	 * Shows plan progress in levels (true) or in XP (false), and remembers it.
	 */
	void setProgressInLevels(boolean levels)
	{
		progressInLevels = levels;
		store.saveProgressInLevels(levels);
		refreshPanel();
	}

	/**
	 * A new order for the parts of the Plan tab (dragged by their title); null for the default order.
	 */
	void setPartOrder(List<String> order)
	{
		partOrder = DataStore.partOrder(order == null ? null : String.join(",", order));
		store.savePartOrder(partOrder);
		refreshPanel();
	}

	void setCollapsed(String part, boolean fold)
	{
		if (fold)
		{
			collapsed.add(part);
		}
		else
		{
			collapsed.remove(part);
		}
		store.saveCollapsed(collapsed);
		refreshPanel();
	}

	long pauseMillis()
	{
		return GoalEngine.pauseMillis(config.pauseMinutes());
	}

	/**
	 * Pauses or resumes the XP tracking of a skill by hand.
	 */
	void setSkillPaused(Skill skill, boolean paused)
	{
		SkillSession session = session(skill);
		if (paused)
		{
			session.pause();
		}
		else
		{
			session.resume(System.currentTimeMillis());
		}
		refreshPanel();
	}

	/**
	 * Starts the XP per hour of a skill over, like the XP Tracker's reset.
	 */
	void resetSkillRate(Skill skill)
	{
		session(skill).reset();
		refreshPanel();
	}

	/**
	 * The game's quest icon (14 by 14), or null while it is not loaded.
	 */
	java.awt.image.BufferedImage questIcon()
	{
		return questIcon;
	}

	/**
	 * The game's achievement diary icon (14 by 14), or null while it is not loaded.
	 */
	java.awt.image.BufferedImage diaryIcon()
	{
		return diaryIcon;
	}

	/**
	 * Whether a skill's XP is tracked now: only the skills of the open goals (the Active and the AFK goal).
	 */
	private boolean tracked(Skill skill)
	{
		for (String method : Plan.METHODS)
		{
			Goal goal = goals.active(method);
			if (goal != null && goal.skill == skill)
			{
				return true;
			}
		}
		return false;
	}

	SkillSession session(Skill skill)
	{
		return sessions.computeIfAbsent(skill, s -> new SkillSession());
	}

	private boolean anyGoalRunning(long now)
	{
		long pause = pauseMillis();
		for (Goal goal : goals.active())
		{
			if (goal.skill != null && !session(goal.skill).paused(now, pause))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Makes a new plan from the "New plan" window: level and training method per skill. Without any level above
	 * your current ones there is no plan (and so no goals).
	 */
	void setPlan(Map<Skill, Integer> targets, Map<Skill, String> methods, String name, List<String> sources)
	{
		onClientThread(() ->
		{
			Plan plan = named(Plan.of(targets, methods, skillXp, maxStep(), config.strategy(), new Random(),
				System.currentTimeMillis(), goalKind()), name);
			if (plan != null && sources != null)
			{
				plan.sources = new ArrayList<>(sources);
			}
			goals.setPlan(plan);
			levelsMet = null;
			checkLevelsReady();
			// The new plan's quests and diaries: read whether they are done, for its checkpoints
			readPlanProgress();
		});
	}

	/**
	 * Changes the current plan ("Edit plan"), keeping what was reached (see GoalEngine.editPlan). In a quest or diary
	 * plan the upcoming goals get checkpoint focus again when your quests are known; otherwise at the next login.
	 */
	void editPlan(Map<Skill, Integer> targets, Map<Skill, String> methods, String name)
	{
		onClientThread(() ->
		{
			Plan plan = goals.plan();
			if (plan == null || plan.complete())
			{
				return;
			}
			Map<String, Integer> target = new LinkedHashMap<>();
			Map<String, String> method = new LinkedHashMap<>();
			targets.forEach((skill, level) -> target.put(skill.name(), level));
			methods.forEach((skill, way) -> method.put(skill.name(), way));
			ProgressionPlannerConfig.CheckpointFocus wanted = config.checkpointFocus();
			List<Plan.Focus> focus = List.of();
			double chance = 0;
			String mode = plan.focus;
			if (plan.sources != null && !plan.sources.isEmpty())
			{
				if (wanted == ProgressionPlannerConfig.CheckpointFocus.OFF)
				{
					mode = wanted.name();
				}
				else if (client.getGameState() == GameState.LOGGED_IN && planProgress != null)
				{
					focus = Checkpoints.focus(checkpoints(plan), player());
					chance = wanted.chance();
					mode = wanted.name();
				}
				else
				{
					// Not known yet: refocus puts them in order at the next login
					mode = null;
				}
			}
			goals.editPlan(target, method, name, focus, chance, mode, maxStep(), config.strategy(), new Random(),
				goalKind());
			levelsMet = null;
			checkLevelsReady();
			refreshPanel();
		});
	}

	/**
	 * Gives the current plan another name (shown at the top of the Plan tab).
	 */
	void renamePlan(String name)
	{
		onClientThread(() -> goals.renamePlan(name));
	}

	/**
	 * Which goals plans are cut into (setting "Goals").
	 */
	private Plan.Kind goalKind()
	{
		return new Plan.Kind(config.goalType(), config.xpGoalsFrom());
	}

	private int maxStep()
	{
		return config.goalSize() == ProgressionPlannerConfig.GoalSize.SMART ? 0 : config.maxStep();
	}

	private static Plan named(Plan plan, String name)
	{
		if (plan != null)
		{
			plan.name = name == null || name.isBlank() ? null : DataStore.cleanName(name);
		}
		return plan;
	}

	/**
	 * Reads which quests and diaries are done and hands the result to the Swing thread (see QuestProgress).
	 */
	void loadProgress(Consumer<Requirements.Progress> then)
	{
		questProgress.load(progress ->
		{
			onProgress(progress);
			then.accept(progress);
		});
	}

	/**
	 * Reads again which quests and diaries are done, for the checkpoints (after a new plan, or a quest or diary was
	 * completed).
	 */
	private void readPlanProgress()
	{
		questProgress.load(this::onProgress);
	}

	/**
	 * What was read from the game (on the Swing thread): kept for the checkpoints, and quests and diaries of the plan
	 * that are now done are noted with the time, for "Recently reached".
	 */
	private void onProgress(Requirements.Progress progress)
	{
		if (progress.finished.isEmpty() && progress.started.isEmpty() && progress.questPoints < 0)
		{
			// Not logged in: nothing was read
			return;
		}
		// The quests and diaries of the plan, with the quests still to do before them as they were until now: a
		// quest of the chain finished just now is no longer in the chain worked out with the new progress
		Set<String> watched = new java.util.HashSet<>();
		for (Checkpoints.Checkpoint checkpoint : checkpointCache)
		{
			watched.add(checkpoint.item.key);
		}
		planProgress = progress;
		long now = System.currentTimeMillis();
		onClientThread(() ->
		{
			goals.markFinished(progress.finished, watched, now);
			refocus();
		});
	}

	/**
	 * Puts the upcoming goals of a quest or diary plan in a new order when the checkpoint focus setting differs from
	 * the one they were put in order with (a new plan, or the setting changed). Needs to know which quests are done,
	 * to put the quests to do first in front; turning focus off does not.
	 */
	private void refocus()
	{
		Plan plan = goals.plan();
		if (plan == null || plan.complete() || plan.sources == null || plan.sources.isEmpty())
		{
			return;
		}
		ProgressionPlannerConfig.CheckpointFocus wanted = config.checkpointFocus();
		String had = plan.focus == null ? ProgressionPlannerConfig.CheckpointFocus.OFF.name() : plan.focus;
		// Needs your levels and quests: while logged out it waits for the next login
		if (wanted.name().equals(had) || client.getGameState() != GameState.LOGGED_IN
			|| wanted != ProgressionPlannerConfig.CheckpointFocus.OFF && planProgress == null)
		{
			return;
		}
		List<Plan.Focus> focus = wanted == ProgressionPlannerConfig.CheckpointFocus.OFF ? List.of()
			: Checkpoints.focus(checkpoints(plan), player());
		goals.refocus(focus, wanted.chance(), wanted.name(), maxStep(), config.strategy(), new Random(), goalKind());
		refreshPanel();
	}

	// ------------------------------------------------------------------ saved plans

	List<DataStore.SavedPlan> savedPlans()
	{
		return store == null ? List.of() : store.loadSavedPlans();
	}

	/**
	 * Saves a copy of the current plan under a name (replacing a saved plan with the same name). False without a
	 * plan.
	 */
	boolean saveCurrentPlan(String name)
	{
		// The copy made for the panel: with what is left of the open goals, and safe to read on this thread
		Plan current = planSnapshot;
		return current != null && addSavedPlan(name, current);
	}

	/**
	 * Saves a copy of a plan under a name, replacing a saved plan with the same name.
	 */
	boolean addSavedPlan(String name, Plan plan)
	{
		return store.putSavedPlan(name, plan);
	}

	/**
	 * A code to share a plan: only its name, levels, methods and quests or diaries (not your levels or progress).
	 */
	String shareCode(Plan plan)
	{
		Plan shared = new Plan();
		shared.name = plan.name;
		shared.target.putAll(plan.target);
		shared.method.putAll(plan.method);
		shared.sources.addAll(plan.sources == null ? List.of() : plan.sources);
		return store.toCode(shared);
	}

	/**
	 * The plan in a shared code, or null when it is not a plan code. Quests and diaries this version does not know
	 * are left out.
	 */
	Plan readShareCode(String code)
	{
		Plan plan = store == null ? null : store.fromCode(code);
		if (plan == null || plan.target.isEmpty())
		{
			return null;
		}
		if (plan.sources == null)
		{
			plan.sources = new ArrayList<>();
		}
		plan.sources.removeIf(key -> key == null || Requirements.get(key) == null);
		return plan;
	}

	/**
	 * Saves a shared plan under a name, made again from your own levels: its goals start at your levels now. Gives
	 * true when saved, false when the saved plans are full, null when you already have every level of it.
	 */
	void importSharedPlan(String name, Plan shared, Consumer<Boolean> done)
	{
		onClientThread(() ->
		{
			Map<Skill, Integer> targets = new java.util.EnumMap<>(Skill.class);
			Map<Skill, String> methods = new java.util.EnumMap<>(Skill.class);
			shared.target.forEach((key, level) ->
			{
				Skill skill = Plan.skill(key);
				if (skill != null)
				{
					targets.put(skill, level);
					methods.put(skill, Plan.AFK.equals(shared.method.get(key)) ? Plan.AFK : Plan.ACTIVE);
				}
			});
			Plan plan = Plan.of(targets, methods, skillXp, maxStep(), config.strategy(), new Random(),
				System.currentTimeMillis(), goalKind());
			if (plan == null)
			{
				// Every level of this plan is reached already: nothing to save
				SwingUtilities.invokeLater(() -> done.accept(null));
				return;
			}
			plan.name = name;
			plan.sources = new ArrayList<>(shared.sources);
			boolean saved = addSavedPlan(name, plan);
			SwingUtilities.invokeLater(() -> done.accept(saved));
		});
	}

	void deleteSavedPlan(String name)
	{
		store.deleteSavedPlan(name);
	}

	/**
	 * Makes a saved plan the current plan: its first goals start, levels you already have are skipped.
	 */
	void useSavedPlan(DataStore.SavedPlan entry)
	{
		Plan copy = store.fromCode(store.toCode(entry.plan));
		if (copy != null)
		{
			copy.completedAt = 0;
			copy.name = entry.name;
			copy.finishedAt.clear();
			onClientThread(() ->
			{
				goals.setPlan(copy);
				levelsMet = null;
				checkLevelsReady();
				readPlanProgress();
			});
		}
	}

	void moveStep(Plan.Step moved, Plan.Step onto)
	{
		onClientThread(() -> goals.moveStep(moved, onto));
	}

	// ------------------------------------------------------------------ Wise Old Man

	void womTabOpened()
	{
		wom.tabOpened();
	}

	void refreshWiseOldMan()
	{
		wom.refreshNow();
	}

	void openWiseOldMan()
	{
		wom.openProfile();
	}

	void showChart(String skill, String period)
	{
		wom.showChart(skill, period);
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * Runs a change on the client thread and refreshes the panel afterwards.
	 */
	private void onClientThread(Runnable change)
	{
		clientThread.invokeLater(() ->
		{
			change.run();
			refreshPanel();
		});
	}

	private void syncFromClient()
	{
		for (Skill skill : Skill.values())
		{
			if (skill != Skill.OVERALL)
			{
				int xp = client.getSkillExperience(skill);
				skillXp.put(skill, xp);
				// The first XP seen is the start of the skill's session, like the XP Tracker
				session(skill).onXp(xp, System.currentTimeMillis());
			}
		}
		goals.syncAll();
		panelDirty = true;
	}

	/**
	 * Adds what a skill's session gained since the last tick (XP and running time) to the remembered rates.
	 */
	private void remember(Skill skill, SkillSession session)
	{
		long xp = session.xpGained();
		long time = session.timeMillis();
		long[] last = counted.computeIfAbsent(skill, s -> new long[]{xp, time});
		// After "Reset /hr" the session starts at 0 again
		if (xp < last[0] || time < last[1])
		{
			last[0] = xp;
			last[1] = time;
			return;
		}
		rates.add(skill, xp - last[0], time - last[1]);
		last[0] = xp;
		last[1] = time;
	}

	/**
	 * The XP tracker counts of the account now logged in (or of the shared profile before logging in).
	 */
	private void loadSessions()
	{
		sessions.clear();
		savedSessions = null;
		store.loadSessions().forEach((name, saved) ->
		{
			Skill skill = Plan.skill(name);
			SkillSession session = SkillSession.restore(saved);
			if (skill != null && skill != Skill.OVERALL && session != null)
			{
				sessions.put(skill, session);
			}
		});
	}

	private void saveSessions()
	{
		if (store == null || sessions.isEmpty() && savedSessions == null)
		{
			return;
		}
		Map<String, long[]> counts = new TreeMap<>();
		sessions.forEach((skill, session) -> counts.put(skill.name(), session.toSave()));
		savedSessions = store.saveSessions(counts, savedSessions);
	}

	private void saveRates()
	{
		if (store != null && rates.takeDirty())
		{
			store.saveRates(rates.toSave());
		}
		// The time trained per day is saved together with the rates
		if (store != null && playTime.takeDirty())
		{
			store.savePlayTime(playTime.toSave());
		}
	}

	/**
	 * The pop-up and the celebration sound for a reached goal, or (goal null) for the whole plan, each when switched on.
	 */
	private void celebrate(Goal goal)
	{
		if (goal == null ? config.planPopup() : config.completionPopup())
		{
			showPopup(goal);
		}
		if (config.celebrationSound())
		{
			sound.play(goal == null ? CelebrationSound.PLAN : CelebrationSound.GOAL, CelebrationSound.VOLUME);
		}
	}

	private void showPopup(Goal goal)
	{
		if (goal == null)
		{
			popup.show("Plan completed!", "You reached all your goals.", null, true);
		}
		else
		{
			popup.show("Goal reached!", goal.xpGoal
				? Plan.name(goal.skill) + " +" + Ui.xpAmount(goal.amount()) + " XP achieved!"
				: Plan.name(goal.skill) + " level " + Experience.getLevelForXp(goal.targetXp) + " achieved!",
				goal.skill == null ? null : skillIconManager.getSkillImage(goal.skill), false);
		}
	}

	// ------------------------------------------------------------------ panel

	private PanelData buildData()
	{
		PanelData data = new PanelData();
		goals.fill(data);
		// The overlay shows the goals whose skill you added to the canvas (off by default)
		List<Goal> shown = new ArrayList<>();
		for (Goal goal : data.activeGoals())
		{
			if (onCanvas(goal.skill))
			{
				shown.add(goal);
			}
		}
		overlayGoals = List.copyOf(shown);
		data.canvas.addAll(canvasSkills);
		data.skillXp.putAll(skillXp);

		data.pauseMillis = pauseMillis();
		data.questBoosts = config.questBoosts();
		// Copies: the panel shows the numbers of this game tick, not numbers that change while it is drawn
		sessions.forEach((skill, session) -> data.sessions.put(skill, session.copy()));
		data.now = System.currentTimeMillis();
		long today = java.time.LocalDate.now().toEpochDay();
		data.today = today;
		data.hoursPerDay = playTime.hoursPerDay(today);
		data.playDays = playTime.wholeDays(today);
		data.showRecentlyReached = config.showRecentlyReached();
		for (Skill skill : Skill.values())
		{
			double rate = rates.xpPerHour(skill);
			if (rate > 0)
			{
				data.rates.put(skill, rate);
			}
		}
		data.infoLabels = new ProgressionPlannerConfig.InfoLabel[]{config.infoTopLeft(), config.infoTopRight(),
			config.infoBottomLeft(), config.infoBottomRight()};
		data.barLabel = config.barLabel();
		data.levelMarkers = config.levelMarkers();
		data.roundedTime = config.timeLeftFormat() == ProgressionPlannerConfig.TimeFormat.ROUNDED;
		data.overview = config.planOverview();
		data.progressInLevels = progressInLevels;
		data.questIcon = questIcon != null;
		data.diaryIcon = diaryIcon != null;
		// Checkpoints only while the levels are known (not logged out)
		if (data.plan != null && !data.plan.sources.isEmpty() && !skillXp.isEmpty())
		{
			data.checkpoints = checkpoints(data.plan);
			Requirements.Progress progress = planProgress;
			data.ironman = progress != null && progress.ironman;
		}
		data.upcomingShown = Math.max(1, Math.min(Plan.MAX_UPCOMING, config.upcomingShown()));
		data.showPlanProgress = config.showPlanProgress();
		data.showSkillOverview = config.showSkillOverview();
		data.showUpcoming = config.showUpcoming();
		data.showCompleted = config.showCompleted();
		wom.fill(data);
		data.collapsed.addAll(collapsed);
		data.partOrder = new ArrayList<>(partOrder);
		return data;
	}

	/**
	 * The goals on the game screen, for the overlay (a copy, safe to read every frame).
	 */
	List<Goal> overlayGoals()
	{
		return overlayGoals;
	}

	/**
	 * Builds the panel's data on the client thread (where the goals and plan change), so the panel always gets a
	 * consistent copy; called from another thread (the panel, the settings) it is passed on to the client thread.
	 */
	private void refreshPanel()
	{
		if (!client.isClientThread())
		{
			clientThread.invokeLater(this::refreshPanel);
			return;
		}
		ProgressionPlannerPanel current = panel;
		if (current != null)
		{
			PanelData data = buildData();
			planSnapshot = data.plan;
			current.update(data);
		}
	}
}
