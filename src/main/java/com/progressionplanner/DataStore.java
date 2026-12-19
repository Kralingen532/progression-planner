package com.progressionplanner;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;

/**
 * Everything the plugin saves, in one place. Data is stored as JSON in RuneLite's config under the group
 * "goalladder". The plan and goals are saved per account (RuneScape profile), the rest is shared by all accounts.
 *
 * Never rename a key: that would make RuneLite forget the saved data. Change the format through migrate() instead.
 */
@Slf4j
class DataStore
{
	/**
	 * Version of the saved data. Raise it when the stored format changes and add a step in migrate().
	 */
	static final int DATA_VERSION = 19;

	private static final String DATA_VERSION_KEY = "dataVersion";
	private static final String GOALS_KEY = "goals";
	private static final String PLAN_KEY = "plan";
	// Plans that are over, for the History tab
	private static final String HISTORY_KEY = "planHistory";
	static final int MAX_HISTORY = 200;
	private static final String SAVED_PLANS_KEY = "savedPlans";
	private static final String RATES_KEY = "rateMemory";
	// Time trained per day, for the "Finish date" (per account)
	private static final String PLAY_TIME_KEY = "playTime";
	// The XP tracker counts of every skill (XP gained, actions, time), per account
	private static final String SESSIONS_KEY = "trackerSessions";
	private static final String CODE_PREFIX = "PP1:";
	// A real plan is a few kilobytes; a pasted code that unpacks to more is refused (a "zip bomb" could fill memory)
	static final int MAX_CODE_BYTES = 1_000_000;
	// A longer text is not even unpacked
	static final int MAX_CODE_CHARS = 2_000_000;
	// The most steps a real plan can have: every skill from level 1 to 99 in steps of one level
	static final int MAX_STEPS = (Skill.values().length - 1) * 98;
	static final int MAX_NAME_LENGTH = 50;
	static final int MAX_SAVED_PLANS = 100;
	// Saved data that could not be read is kept under its key plus this, so it is not lost when saving again
	private static final String BROKEN_SUFFIX = ".broken";
	// The other parts of the Plan tab that are folded away ("progress", "skills", "upcoming"), comma separated
	private static final String COLLAPSED_KEY = "collapsedSections";
	// The plugin version whose "updated" chat message was shown (or that was the first one used)
	private static final String SEEN_VERSION_KEY = "seenVersion";
	// The order of the parts of the Plan tab, comma separated (see GoalsView.PARTS)
	private static final String PART_ORDER_KEY = "panelOrder";
	// Whether plan progress is shown in levels instead of XP (the Levels / XP switch in the Plan tab)
	private static final String PROGRESS_LEVELS_KEY = "progressInLevels";

	/**
	 * Settings and data of earlier versions that no longer exist: removed goal types (bosses, clues, quests, diaries,
	 * combat achievements, slayer, collection log), the old training methods, XP rates and Summary tab, and options
	 * that were replaced (overlay on/off, auto reset, the "Reset goal" tick box, ...).
	 */
	private static final List<String> REMOVED_KEYS = List.of(
		// Before version 4
		// ("goalSize" was here too, but that key is used again by the Goal size setting, so it must stay)
		"hoursPerWeek", "minStep", "sideProject", "membersContent", "clueGoalSize", "sections",
		"deferredCollapsed", "libraryPrefs", "methods",
		// Version 5 to 13
		"overlayRate", "overlayTimeLeft", "keepAfkGoal", "recentFirst", "xpRates", "skillCategories", "activeGoals",
		"autoGoals", "milestoneGoals", "lastSkill", "showOverlay", "canvasHidden", "resetMinutes", "resetPlan",
		// Version 14: the Developer test options
		"devGoalPopup", "devPlanPopup", "devNotification", "devShowInfo", "devForgetRates",
		// Version 15: the pop-up sound became the RuneLite notification
		"completionSound",
		// Version 16: level 99 skills are always left out of the New plan window
		"hideMaxed",
		// Version 17: no RuneLite notification any more; the pop-up and the celebration sound remain
		"goalNotification",
		// Version 18: the celebration sound always plays at the same volume
		"celebrationVolume",
		// Version 19: Completed moved to the History tab, which does not fold
		"completedCollapsed",
		// Other goal types (version 6)
		"notifyOnComplete", "notifyDesktop", "clueAmount", "weightSkills", "weightBosses", "weightClues",
		"weightQuests", "weightOther", "diaryGoals", "combatGoals", "slayerGoals", "collectionLogGoals", "caEasy",
		"caMedium", "caHard", "caElite", "caMaster", "caGrandmaster", "bossKcSize", "bossBarrows", "bossScurrius",
		"bossGiantMole", "bossDerangedArchaeologist", "bossDagannothKings", "bossSarachnis", "bossPerilousMoons",
		"bossKalphiteQueen", "bossKreearra", "bossCommanderZilyana", "bossGeneralGraardor", "bossKrilTsutsaroth",
		"bossTheHueycoatl", "bossCorporealBeast", "bossNex", "bossChaosFanatic", "bossCrazyArchaeologist",
		"bossScorpia", "bossKingBlackDragon", "bossChaosElemental", "bossCalvarionVetion", "bossSpindelVenenatis",
		"bossArtioCallisto", "bossBrutus", "bossObor", "bossBryophyta", "bossAmoxliatl", "bossRoyalTitans",
		"bossDoomofMokhaiotl", "bossMadAngel", "bossZulrah", "bossVorkath", "bossPhantomMuspah", "bossMaggotKing",
		"bossNightmare", "bossYama", "bossDukeSucellus", "bossTheLeviathan", "bossTheWhisperer", "bossVardorvis",
		"bossShellbaneGryphon", "bossGrotesqueGuardians", "bossAbyssalSire", "bossKraken", "bossCerberus",
		"bossAraxxor", "bossThermonuclearSmokeDevil", "bossAlchemicalHydra", "bossGauntlet", "bossFightCaves",
		"bossInferno", "bossFortisColosseum", "bossTempoross", "bossWintertodt", "bossZalcano",
		"bossChambersofXeric", "bossTheatreofBlood", "bossTombsofAmascut", "bossTheFracturedArchive");

	private final ConfigManager configManager;
	private final Gson gson;
	private final String group;

	DataStore(ConfigManager configManager, Gson gson, String group)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.group = group;
	}

	/**
	 * Brings saved data up to DATA_VERSION: settings of earlier versions that no longer exist are removed. Goals and
	 * plans of earlier versions are dropped when they are loaded (GoalEngine.load, loadPlan).
	 */
	void migrate()
	{
		int version = 0;
		String saved = configManager.getConfiguration(group, DATA_VERSION_KEY);
		if (saved != null)
		{
			try
			{
				version = Integer.parseInt(saved.trim());
			}
			catch (NumberFormatException e)
			{
				log.warn("Unreadable data version \"{}\", treating it as 0", saved);
			}
		}

		if (version >= DATA_VERSION)
		{
			return;
		}
		log.debug("Migrating saved data from version {} to {}", version, DATA_VERSION);
		// Version 18: the "In turn" skill order is gone; back to the default (Random)
		if ("ROUND_ROBIN".equals(configManager.getConfiguration(group, "strategy")))
		{
			configManager.unsetConfiguration(group, "strategy");
		}
		for (String key : REMOVED_KEYS)
		{
			if (configManager.getConfiguration(group, key) != null)
			{
				configManager.unsetConfiguration(group, key);
			}
		}
		configManager.setConfiguration(group, DATA_VERSION_KEY, String.valueOf(DATA_VERSION));
	}

	/**
	 * Whether a key of the config group is the plugin's own saved data, not a setting.
	 */
	static boolean isDataKey(String key)
	{
		return key != null && (DATA_VERSION_KEY.equals(key) || GOALS_KEY.equals(key) || PLAN_KEY.equals(key)
			|| HISTORY_KEY.equals(key)
			|| SAVED_PLANS_KEY.equals(key) || RATES_KEY.equals(key) || SESSIONS_KEY.equals(key)
			|| PLAY_TIME_KEY.equals(key)
			|| COLLAPSED_KEY.equals(key) || PROGRESS_LEVELS_KEY.equals(key) || PART_ORDER_KEY.equals(key)
			|| SEEN_VERSION_KEY.equals(key)
			|| key.endsWith(BROKEN_SUFFIX));
	}

	// ------------------------------------------------------------------ shared by all accounts

	/**
	 * Which parts of the Plan tab are folded away (for every account alike).
	 */
	Set<String> loadCollapsed()
	{
		Set<String> collapsed = new HashSet<>();
		String saved = configManager.getConfiguration(group, COLLAPSED_KEY);
		if (saved != null)
		{
			for (String part : saved.split(","))
			{
				if (!part.isBlank() && part.length() <= 20)
				{
					collapsed.add(part.trim());
				}
			}
		}
		return collapsed;
	}

	void saveCollapsed(Set<String> collapsed)
	{
		configManager.setConfiguration(group, COLLAPSED_KEY, String.join(",", new TreeSet<>(collapsed)));
	}

	/**
	 * Whether the "updated" chat message is still to be shown for this version: only for someone who used the plugin
	 * before (it saved data) and has not seen it yet. A new user does not get it; this version counts as seen. Call
	 * before migrate, which saves the data version.
	 */
	boolean updateNoticeDue(String version)
	{
		if (version.equals(configManager.getConfiguration(group, SEEN_VERSION_KEY)))
		{
			return false;
		}
		if (configManager.getConfiguration(group, DATA_VERSION_KEY) == null)
		{
			saveSeenVersion(version);
			return false;
		}
		return true;
	}

	void saveSeenVersion(String version)
	{
		configManager.setConfiguration(group, SEEN_VERSION_KEY, version);
	}

	/**
	 * The order of the parts of the Plan tab: the saved order, with parts it does not know left out and parts it
	 * lacks added right after the part they follow by default.
	 */
	List<String> loadPartOrder()
	{
		return partOrder(configManager.getConfiguration(group, PART_ORDER_KEY));
	}

	static List<String> partOrder(String saved)
	{
		List<String> order = new ArrayList<>();
		if (saved != null)
		{
			for (String part : saved.split(","))
			{
				String id = part.trim();
				if (GoalsView.PARTS.contains(id) && !order.contains(id))
				{
					order.add(id);
				}
			}
		}
		// A part the saved order does not have (new in this version) goes right after the part before it by default
		for (int i = 0; i < GoalsView.PARTS.size(); i++)
		{
			String id = GoalsView.PARTS.get(i);
			if (!order.contains(id))
			{
				int at = 0;
				for (int before = i - 1; before >= 0; before--)
				{
					int place = order.indexOf(GoalsView.PARTS.get(before));
					if (place >= 0)
					{
						at = place + 1;
						break;
					}
				}
				order.add(at, id);
			}
		}
		return order;
	}

	void savePartOrder(List<String> order)
	{
		if (order == null || order.equals(GoalsView.PARTS))
		{
			configManager.unsetConfiguration(group, PART_ORDER_KEY);
		}
		else
		{
			configManager.setConfiguration(group, PART_ORDER_KEY, String.join(",", order));
		}
	}

	boolean loadProgressInLevels()
	{
		return Boolean.parseBoolean(configManager.getConfiguration(group, PROGRESS_LEVELS_KEY));
	}

	void saveProgressInLevels(boolean levels)
	{
		configManager.setConfiguration(group, PROGRESS_LEVELS_KEY, String.valueOf(levels));
	}

	// ------------------------------------------------------------------ per account

	/**
	 * Goals of the current account. Goals of older versions are dropped by GoalEngine.load.
	 */
	List<Goal> loadGoals()
	{
		List<Goal> loaded = readList(GOALS_KEY, new TypeToken<List<Goal>>()
		{
		}.getType());
		loaded.removeIf(goal -> goal == null || goal.id == null);
		return loaded;
	}

	/**
	 * The level plan made with "New plan" for this account, or null.
	 */
	Plan loadPlan()
	{
		String json = readAccount(PLAN_KEY);
		if (json == null || json.isEmpty())
		{
			return null;
		}
		try
		{
			return valid(gson.fromJson(json, Plan.class));
		}
		catch (JsonParseException e)
		{
			log.warn("Could not read the saved plan; it is kept as \"{}\"", PLAN_KEY + BROKEN_SUFFIX, e);
			keepBroken(PLAN_KEY, json);
			return null;
		}
	}

	/**
	 * The plan, or null when it is not usable. Plans of versions before 9 had no training methods and no queue.
	 * Damaged parts (from a damaged save or a changed code) are repaired or left out, so they can never break the
	 * panel: skills RuneLite does not know, steps without a valid training method or levels, missing start levels.
	 */
	static Plan valid(Plan plan)
	{
		if (plan == null || plan.target == null || plan.method == null || plan.queue == null)
		{
			return null;
		}
		if (plan.start == null)
		{
			plan.start = new LinkedHashMap<>();
		}
		// Levels are used to look up XP: a level outside 1 to 99 would make the panel fail
		plan.start.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue() < 1
			|| entry.getValue() > 99);
		plan.target.entrySet().removeIf(entry -> Plan.skill(entry.getKey()) == null || entry.getValue() == null
			|| entry.getValue() < 1 || entry.getValue() > 99);
		plan.method.entrySet().removeIf(entry -> !plan.target.containsKey(entry.getKey())
			|| !Plan.ACTIVE.equals(entry.getValue()) && !Plan.AFK.equals(entry.getValue()));
		plan.target.keySet().retainAll(plan.method.keySet());
		plan.queue.removeIf(step -> step == null || step.skill() == null
			|| !Plan.ACTIVE.equals(step.method) && !Plan.AFK.equals(step.method)
			|| step.from < 1 || step.to > 99
			|| (step.toXp > 0 ? step.toXp <= step.fromXp || step.fromXp < 0 || step.toXp > Experience.getXpForLevel(99)
				: step.to <= step.from));
		plan.name = plan.name == null ? null : cleanName(plan.name);
		// Checkpoints: only quests and diaries this version knows, each once (older plans have none); the dates
		// they (or quests before them) were done, for quests this version knows
		List<String> sources = new ArrayList<>();
		if (plan.sources != null)
		{
			for (String key : plan.sources)
			{
				if (key != null && Requirements.get(key) != null && !sources.contains(key)
					&& sources.size() < Requirements.all().size())
				{
					sources.add(key);
				}
			}
		}
		plan.sources = sources;
		Map<String, Long> finishedAt = new LinkedHashMap<>();
		if (plan.finishedAt != null)
		{
			plan.finishedAt.forEach((key, time) ->
			{
				if (key != null && time != null && time > 0 && Requirements.get(key) != null
					&& finishedAt.size() < Requirements.all().size())
				{
					finishedAt.put(key, time);
				}
			});
		}
		plan.finishedAt = finishedAt;
		// More steps than a real plan can have: nothing in such a plan can be trusted
		return plan.target.isEmpty() || plan.queue.size() > MAX_STEPS ? null : plan;
	}

	/**
	 * A plan you saved to use again later ("Saved plans"), per account.
	 */
	static final class SavedPlan
	{
		String name;
		long savedAt;
		Plan plan;
	}

	/**
	 * Remembered XP and training time per skill (RateMemory), per account.
	 */
	Map<String, long[]> loadRates()
	{
		String json = readAccount(RATES_KEY);
		if (json == null || json.isEmpty())
		{
			return null;
		}
		try
		{
			return gson.fromJson(json, new TypeToken<Map<String, long[]>>()
			{
			}.getType());
		}
		catch (JsonParseException e)
		{
			log.warn("Could not read the remembered XP rates; they are kept as \"{}\"", RATES_KEY + BROKEN_SUFFIX, e);
			keepBroken(RATES_KEY, json);
			return null;
		}
	}

	void saveRates(Map<String, long[]> rates)
	{
		writeAccount(RATES_KEY, gson.toJson(rates));
	}

	/**
	 * The time trained per day of the current account (see PlayTime); null when none or unreadable.
	 */
	Map<String, Long> loadPlayTime()
	{
		String json = readAccount(PLAY_TIME_KEY);
		if (json == null || json.isEmpty())
		{
			return null;
		}
		try
		{
			return gson.fromJson(json, new TypeToken<Map<String, Long>>()
			{
			}.getType());
		}
		catch (RuntimeException e)
		{
			log.warn("Could not read the time trained per day; it starts again", e);
			return null;
		}
	}

	void savePlayTime(Map<String, Long> playTime)
	{
		writeAccount(PLAY_TIME_KEY, gson.toJson(playTime));
	}

	/**
	 * The XP tracker counts of the current account (skill name to XP gained, actions, time); empty when none.
	 */
	Map<String, long[]> loadSessions()
	{
		String json = readAccount(SESSIONS_KEY);
		if (json == null || json.isEmpty())
		{
			return new LinkedHashMap<>();
		}
		try
		{
			Map<String, long[]> saved = gson.fromJson(json, new TypeToken<Map<String, long[]>>()
			{
			}.getType());
			return saved == null ? new LinkedHashMap<>() : saved;
		}
		catch (JsonParseException e)
		{
			log.warn("Could not read the XP tracker counts; they are kept as \"{}\"", SESSIONS_KEY + BROKEN_SUFFIX, e);
			keepBroken(SESSIONS_KEY, json);
			return new LinkedHashMap<>();
		}
	}

	/**
	 * Saves the counts when they differ from last (what the previous save wrote), and returns what they are now.
	 */
	String saveSessions(Map<String, long[]> sessions, String last)
	{
		String json = gson.toJson(sessions);
		if (!json.equals(last))
		{
			writeAccount(SESSIONS_KEY, json);
		}
		return json;
	}

	List<SavedPlan> loadSavedPlans()
	{
		List<SavedPlan> saved = readList(SAVED_PLANS_KEY, new TypeToken<List<SavedPlan>>()
		{
		}.getType());
		saved.removeIf(entry -> entry == null || entry.name == null || valid(entry.plan) == null);
		return saved;
	}

	void saveSavedPlans(List<SavedPlan> saved)
	{
		writeAccount(SAVED_PLANS_KEY, gson.toJson(saved));
	}

	/**
	 * Saves a copy of a plan under a name, replacing a saved plan with the same name (ignoring case). False without
	 * a usable plan or name.
	 */
	boolean putSavedPlan(String name, Plan plan)
	{
		Plan copy = plan == null ? null : fromCode(toCode(plan));
		String clean = cleanName(name);
		if (copy == null || clean.isEmpty())
		{
			return false;
		}
		List<SavedPlan> saved = loadSavedPlans();
		boolean replaces = saved.removeIf(entry -> entry.name.equalsIgnoreCase(clean));
		if (!replaces && saved.size() >= MAX_SAVED_PLANS)
		{
			return false;
		}
		copy.name = clean;
		SavedPlan entry = new SavedPlan();
		entry.name = clean;
		entry.savedAt = System.currentTimeMillis();
		entry.plan = copy;
		saved.add(entry);
		saveSavedPlans(saved);
		return true;
	}

	/**
	 * A saved plan's name: trimmed, without line breaks, at most MAX_NAME_LENGTH characters.
	 */
	static String cleanName(String name)
	{
		String clean = name == null ? "" : name.replaceAll("\\s+", " ").trim();
		return clean.length() > MAX_NAME_LENGTH ? clean.substring(0, MAX_NAME_LENGTH).trim() : clean;
	}

	void deleteSavedPlan(String name)
	{
		List<SavedPlan> saved = loadSavedPlans();
		saved.removeIf(entry -> entry.name.equals(name));
		saveSavedPlans(saved);
	}

	/**
	 * A plan as a code of letters and digits, to keep somewhere else or to paste on another account.
	 */
	String toCode(Plan plan)
	{
		try
		{
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (GZIPOutputStream zip = new GZIPOutputStream(bytes))
			{
				zip.write(gson.toJson(plan).getBytes(StandardCharsets.UTF_8));
			}
			return CODE_PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/**
	 * The plan in a code made by toCode, or null when the code is not a plan.
	 */
	Plan fromCode(String code)
	{
		String text = code == null ? "" : code.trim();
		if (!text.startsWith(CODE_PREFIX) || text.length() > MAX_CODE_CHARS)
		{
			return null;
		}
		try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(
			Base64.getDecoder().decode(text.substring(CODE_PREFIX.length())))))
		{
			byte[] json = zip.readNBytes(MAX_CODE_BYTES + 1);
			if (json.length > MAX_CODE_BYTES)
			{
				log.debug("Plan code too large");
				return null;
			}
			return valid(gson.fromJson(new String(json, StandardCharsets.UTF_8), Plan.class));
		}
		catch (IOException | IllegalArgumentException | JsonParseException e)
		{
			log.debug("Not a plan code", e);
			return null;
		}
	}

	void savePlan(Plan plan)
	{
		if (plan == null)
		{
			if (readAccount(PLAN_KEY) != null)
			{
				removeAccount(PLAN_KEY);
			}
			return;
		}
		writeAccount(PLAN_KEY, gson.toJson(plan));
	}

	/**
	 * The plans of this account that are over (History tab), oldest first. Damaged entries are left out.
	 */
	List<PlanRecord> loadHistory()
	{
		List<PlanRecord> loaded = readList(HISTORY_KEY, new TypeToken<List<PlanRecord>>()
		{
		}.getType());
		loaded.removeIf(record -> record == null || record.endedAt <= 0 || record.startedAt > record.endedAt
			|| record.goals < 0 || record.levels < 0);
		for (PlanRecord record : loaded)
		{
			record.name = record.name == null ? null : cleanName(record.name);
		}
		return loaded;
	}

	void saveHistory(List<PlanRecord> history)
	{
		writeAccount(HISTORY_KEY, gson.toJson(history));
	}

	void saveGoals(List<Goal> goals)
	{
		writeAccount(GOALS_KEY, gson.toJson(goals));
	}

	/**
	 * Without a known RuneScape profile the shared keys are used, like the plugin always did.
	 */
	private String readAccount(String key)
	{
		return configManager.getRSProfileKey() != null
			? configManager.getRSProfileConfiguration(group, key)
			: configManager.getConfiguration(group, key);
	}

	private void removeAccount(String key)
	{
		if (configManager.getRSProfileKey() != null)
		{
			configManager.unsetRSProfileConfiguration(group, key);
		}
		else
		{
			configManager.unsetConfiguration(group, key);
		}
	}

	private void writeAccount(String key, String json)
	{
		if (configManager.getRSProfileKey() != null)
		{
			configManager.setRSProfileConfiguration(group, key, json);
		}
		else
		{
			configManager.setConfiguration(group, key, json);
		}
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * A saved list of this account. When it cannot be read, it is kept under the key plus ".broken" (so saving again
	 * does not destroy it) and an empty list is returned.
	 */
	private <T> List<T> readList(String key, Type type)
	{
		String json = readAccount(key);
		if (json == null || json.isEmpty())
		{
			return new ArrayList<>();
		}

		try
		{
			List<T> loaded = gson.fromJson(json, type);
			return loaded == null ? new ArrayList<>() : loaded;
		}
		catch (JsonParseException e)
		{
			log.warn("Could not read saved data \"{}\"; it is kept as \"{}\"", key, key + BROKEN_SUFFIX, e);
			keepBroken(key, json);
			return new ArrayList<>();
		}
	}

	private void keepBroken(String key, String json)
	{
		if (configManager != null)
		{
			writeAccount(key + BROKEN_SUFFIX, json);
		}
	}
}
