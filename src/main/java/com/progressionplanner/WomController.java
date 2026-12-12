package com.progressionplanner;

import com.google.gson.Gson;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.LinkBrowser;
import okhttp3.OkHttpClient;

/**
 * The WOM tab's side of the plugin: which player is logged in, the data loaded from Wise Old Man, and the chart
 * chosen under "XP gained per skill". Loads in the background (see WiseOldMan) and asks for a panel refresh when
 * something arrives. Nothing is sent while Wise Old Man is switched off in the settings.
 */
final class WomController
{
	// At most one refresh every 15 seconds; data older than ten minutes is loaded again when the tab is opened
	private static final long COOLDOWN_MILLIS = 15_000L;
	private static final long STALE_MILLIS = 10 * 60_000L;

	private final OkHttpClient http;
	private final Gson gson;
	private final ClientThread clientThread;
	private final BooleanSupplier enabled;
	private final Runnable refreshPanel;

	private volatile String playerName;
	private volatile WiseOldMan.Data data;
	private volatile boolean loading;
	// Set when the plugin stops: answers that arrive later are dropped and nothing new is asked
	private volatile boolean stopped;
	// After "too many requests": nothing is asked before this time
	private volatile long waitUntil;
	// How long to wait after "too many requests"
	static final long RATE_LIMIT_WAIT_MILLIS = 60_000;
	// The chart chosen under "XP gained per skill" (Wise Old Man's names) and the charts being loaded
	private volatile String chartSkill = "overall";
	private volatile String chartPeriod = "week";
	private final Set<String> chartsLoading = ConcurrentHashMap.newKeySet();

	WomController(OkHttpClient http, Gson gson, ClientThread clientThread, BooleanSupplier enabled,
		Runnable refreshPanel)
	{
		this.http = http;
		this.gson = gson;
		this.clientThread = clientThread;
		this.enabled = enabled;
		this.refreshPanel = refreshPanel;
	}

	/**
	 * The name of the player logged in (called every game tick). A new name loads that player's data.
	 */
	void setPlayer(String name)
	{
		String clean = name == null ? null : name.replace(' ', ' ');
		if (clean != null && !clean.equals(playerName))
		{
			playerName = clean;
			data = null;
			refreshPanel.run();
			refresh();
		}
	}

	/**
	 * Wise Old Man was switched on (load the data) or off (forget it).
	 */
	void enabledChanged()
	{
		if (enabled.getAsBoolean())
		{
			refresh();
		}
		else
		{
			data = null;
		}
	}

	/**
	 * Forgets the loaded data (when the plugin stops).
	 */
	void clear()
	{
		stopped = true;
		data = null;
	}

	/**
	 * The Refresh button: loads the data again now (at most once every 15 seconds, and not within a minute of "too
	 * many requests"; see refresh).
	 */
	void refreshNow()
	{
		clientThread.invokeLater(this::refresh);
	}

	/**
	 * The WOM tab was opened: data older than ten minutes is loaded again.
	 */
	void tabOpened()
	{
		WiseOldMan.Data current = data;
		if (current == null || System.currentTimeMillis() - current.fetchedAt > STALE_MILLIS)
		{
			clientThread.invokeLater(this::refresh);
		}
		else
		{
			clientThread.invokeLater(this::loadChart);
		}
	}

	/**
	 * Opens the player's profile on Wise Old Man in the browser.
	 */
	void openProfile()
	{
		String name = playerName;
		if (name != null && !name.isEmpty())
		{
			LinkBrowser.browse(WiseOldMan.profileUrl(name));
		}
	}

	/**
	 * Chooses the chart under "XP gained per skill" (Wise Old Man's names: "mining", "week") and loads it.
	 */
	void showChart(String skill, String period)
	{
		chartSkill = skill;
		chartPeriod = period;
		clientThread.invokeLater(() ->
		{
			refreshPanel.run();
			loadChart();
		});
	}

	/**
	 * Puts what the WOM tab shows into the panel's data.
	 */
	void fill(PanelData panel)
	{
		panel.playerName = playerName;
		panel.wom = data;
		panel.womLoading = loading;
		panel.chartSkill = chartSkill;
		panel.chartPeriod = chartPeriod;
		// "Loading" too while another chart is on its way: the chosen one is loaded right after it
		WiseOldMan.Data current = data;
		panel.chartLoading = !chartsLoading.isEmpty() && (current == null
			|| !current.charts.containsKey(WiseOldMan.chartKey(chartSkill, chartPeriod)));
		panel.womEnabled = enabled.getAsBoolean();
	}

	/**
	 * Loads the player's data from Wise Old Man in the background (at most once every 15 seconds).
	 */
	private void refresh()
	{
		String name = playerName;
		if (stopped || name == null || name.isEmpty() || loading || !enabled.getAsBoolean()
			|| System.currentTimeMillis() < waitUntil)
		{
			return;
		}

		WiseOldMan.Data previous = data;
		if (previous != null && System.currentTimeMillis() - previous.fetchedAt < COOLDOWN_MILLIS)
		{
			return;
		}

		loading = true;
		refreshPanel.run();
		WiseOldMan.load(http, gson, name).thenAccept(result ->
		{
			// Only for the player still logged in, and not after Wise Old Man was switched off meanwhile
			boolean samePlayer = name.equals(playerName);
			loading = false;
			if (stopped)
			{
				return;
			}
			if (result.rateLimited)
			{
				waitUntil = System.currentTimeMillis() + RATE_LIMIT_WAIT_MILLIS;
			}
			if (samePlayer && enabled.getAsBoolean())
			{
				data = result;
			}
			clientThread.invokeLater(() ->
			{
				refreshPanel.run();
				if (samePlayer)
				{
					loadChart();
				}
				else
				{
					// Another account logged in while this was loading: load that account's data now
					refresh();
				}
			});
		});
	}

	/**
	 * Loads the chosen chart in the background, once per refresh of the Wise Old Man data. One chart at a time: when
	 * the skill or period is switched quickly, only the chart chosen last is loaded after the one on its way, which
	 * keeps the plugin well within Wise Old Man's request limit.
	 */
	private void loadChart()
	{
		WiseOldMan.Data current = data;
		String name = playerName;
		String skill = chartSkill;
		String period = chartPeriod;
		String key = WiseOldMan.chartKey(skill, period);
		if (stopped || System.currentTimeMillis() < waitUntil || current == null || current.error != null
			|| !current.tracked || name == null
			|| current.charts.containsKey(key) || !chartsLoading.isEmpty() || !chartsLoading.add(key))
		{
			return;
		}
		current.failedCharts.remove(key);
		refreshPanel.run();
		WiseOldMan.loadChart(http, gson, name, skill, period).thenAccept(points ->
		{
			if (points == null)
			{
				current.failedCharts.add(key);
			}
			else if (enabled.getAsBoolean() && !stopped)
			{
				current.charts.put(key, points);
			}
			chartsLoading.remove(key);
			if (stopped)
			{
				return;
			}
			clientThread.invokeLater(() ->
			{
				refreshPanel.run();
				// Another chart may have been chosen meanwhile
				loadChart();
			});
		});
	}
}
