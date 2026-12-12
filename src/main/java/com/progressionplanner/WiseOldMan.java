package com.progressionplanner;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Reads a player's data from the Wise Old Man API (https://docs.wiseoldman.net).
 * Without an API key the limit is 20 requests per minute, so one refresh uses only five requests (plus one per
 * chart), and the plugin does not refresh more than once every 15 seconds. Requests run on OkHttp's own threads.
 */
@Slf4j
final class WiseOldMan
{
	private static final String API = "https://api.wiseoldman.net/v2";
	private static final String WEBSITE = "https://wiseoldman.net";
	private static final String[] PERIODS = {"day", "week", "month", "year"};
	static final int MAX_RESPONSE_BYTES = 5_000_000;
	private static final String USER_AGENT = "RuneLite Progression Planner plugin (github.com/Kralingen532/progression-planner)";

	private WiseOldMan()
	{
	}

	/**
	 * Overall XP gained in a period ("day", "week", "month" or "year").
	 */
	static final class Gain
	{
		String period;
		long xp;
	}

	/**
	 * Everything the WOM tab shows. A new object is made for every refresh, so it can be read from any thread.
	 */
	static final class Data
	{
		boolean tracked = true;
		String error;
		String build;
		String type;
		double ehp;
		double ttm;
		long fetchedAt;
		// Wise Old Man said "too many requests" (HTTP 429): wait a minute before asking again
		boolean rateLimited;
		List<Gain> gains = new ArrayList<>();
		// XP charts loaded so far, by chart key ("mining/week")
		final Map<String, List<Point>> charts = new ConcurrentHashMap<>();
		// Charts whose last try failed; tried again when chosen again
		final Set<String> failedCharts = ConcurrentHashMap.newKeySet();
	}

	/**
	 * The key of a chart: Wise Old Man's skill name ("overall", "mining") and period ("day", "week", ...).
	 */
	static String chartKey(String skill, String period)
	{
		return skill + "/" + period;
	}

	static final class Point
	{
		final long time;
		final long xp;

		Point(long time, long xp)
		{
			this.time = time;
			this.xp = xp;
		}
	}

	static String profileUrl(String username)
	{
		return WEBSITE + "/players/" + encode(username);
	}

	private static String encode(String username)
	{
		return URLEncoder.encode(username, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/**
	 * Loads the player's data on OkHttp's own threads (nothing waits for the network). The future always completes
	 * with data; a problem is in its error field.
	 */
	static CompletableFuture<Data> load(OkHttpClient http, Gson gson, String username)
	{
		Data data = new Data();
		data.fetchedAt = System.currentTimeMillis();
		String name = encode(username);
		return send(http, gson, API + "/players/" + name).thenCompose(details ->
		{
			if (details.code == 404)
			{
				data.tracked = false;
				return CompletableFuture.completedFuture(data);
			}
			if (!details.ok)
			{
				data.error = details.message;
				data.rateLimited = details.code == 429;
				return CompletableFuture.completedFuture(data);
			}
			readDetails(data, details.json);
			List<CompletableFuture<Reply>> gains = new ArrayList<>();
			for (String period : PERIODS)
			{
				gains.add(send(http, gson, API + "/players/" + name + "/gained?period=" + period));
			}
			return CompletableFuture.allOf(gains.toArray(new CompletableFuture<?>[0])).thenApply(done ->
			{
				for (int i = 0; i < PERIODS.length; i++)
				{
					Reply gained = gains.get(i).join();
					if (!gained.ok)
					{
						data.error = gained.message;
						data.rateLimited = gained.code == 429;
						data.gains.clear();
						return data;
					}
					data.gains.add(readGain(PERIODS[i], gained.json));
				}
				return data;
			});
		}).exceptionally(e ->
		{
			log.debug("Wise Old Man request failed", e);
			data.error = "Could not reach Wise Old Man. Check your connection.";
			return data;
		});
	}

	/**
	 * A skill's total XP over a period, oldest first, for a chart: one request. Null when it could not be loaded
	 * (no connection, too many requests), so it is not kept and can be tried again.
	 */
	static CompletableFuture<List<Point>> loadChart(OkHttpClient http, Gson gson, String username, String skill,
		String period)
	{
		return send(http, gson, API + "/players/" + encode(username) + "/snapshots/timeline?metric=" + skill
			+ timeRange(period, Instant.now()))
			.thenApply(timeline -> timeline.ok ? readTimeline(timeline.json) : null)
			.exceptionally(e ->
			{
				log.debug("Wise Old Man chart request failed", e);
				return null;
			});
	}

	// The chart's own periods beyond Wise Old Man's: three months, and the last N days ("days:45")
	static final String THREE_MONTHS = "3months";
	static final String DAYS_PREFIX = "days:";
	static final int MAX_DAYS = 3650;

	/**
	 * The time range of a chart as query parameters: Wise Old Man's own period ("&period=week"), or a start and an
	 * end date for three months or the last N days (Wise Old Man takes either a period or both dates).
	 */
	static String timeRange(String period, Instant now)
	{
		Instant start;
		if (THREE_MONTHS.equals(period))
		{
			start = now.atZone(java.time.ZoneOffset.UTC).minusMonths(3).toInstant();
		}
		else if (period != null && period.startsWith(DAYS_PREFIX))
		{
			start = now.minus(java.time.Duration.ofDays(customDays(period)));
		}
		else
		{
			return "&period=" + period;
		}
		return "&startDate=" + encode(start.toString()) + "&endDate=" + encode(now.toString());
	}

	/**
	 * The number of days of a custom period ("days:45" is 45), between 1 and MAX_DAYS.
	 */
	static int customDays(String period)
	{
		try
		{
			int days = Integer.parseInt(period.substring(DAYS_PREFIX.length()).trim());
			return Math.max(1, Math.min(MAX_DAYS, days));
		}
		catch (RuntimeException e)
		{
			return 90;
		}
	}

	private static final class Reply
	{
		int code;
		boolean ok;
		String message;
		JsonElement json;
	}

	/**
	 * A GET request, answered on OkHttp's threads.
	 */
	private static CompletableFuture<Reply> send(OkHttpClient http, Gson gson, String url)
	{
		Request request = new Request.Builder()
			.url(url)
			.header("User-Agent", USER_AGENT)
			.header("Accept", "application/json")
			.get()
			.build();
		CompletableFuture<Reply> future = new CompletableFuture<>();
		http.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				future.completeExceptionally(e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (response)
				{
					Reply reply = new Reply();
					reply.code = response.code();
					reply.ok = response.isSuccessful();
					String body = readLimited(response.body());
					try
					{
						reply.json = gson.fromJson(body, JsonElement.class);
					}
					catch (RuntimeException e)
					{
						// Not JSON, the status code says enough
					}
					if (!reply.ok)
					{
						reply.message = failureMessage(reply.code, reply.json);
					}
					future.complete(reply);
				}
				catch (IOException | RuntimeException e)
				{
					future.completeExceptionally(e);
				}
			}
		});
		return future;
	}

	/**
	 * The answer as text, at most MAX_RESPONSE_BYTES: Wise Old Man's answers are a few kilobytes, so a much larger
	 * one is refused instead of filling memory.
	 */
	private static String readLimited(ResponseBody body) throws IOException
	{
		if (body == null)
		{
			return "";
		}
		try (InputStream in = body.byteStream())
		{
			byte[] bytes = in.readNBytes(MAX_RESPONSE_BYTES + 1);
			if (bytes.length > MAX_RESPONSE_BYTES)
			{
				throw new IOException("Wise Old Man's answer is too large");
			}
			return new String(bytes, StandardCharsets.UTF_8);
		}
	}

	private static String failureMessage(int code, JsonElement json)
	{
		if (code == 429)
		{
			return "Wise Old Man says: too many requests or updated too recently. Try again in a minute.";
		}

		if (json != null && json.isJsonObject() && json.getAsJsonObject().has("message"))
		{
			return "Wise Old Man: " + json.getAsJsonObject().get("message").getAsString();
		}
		return "Wise Old Man returned error " + code + ".";
	}

	private static void readDetails(Data data, JsonElement json)
	{
		if (json == null || !json.isJsonObject())
		{
			return;
		}

		JsonObject player = json.getAsJsonObject();
		data.build = string(player, "build");
		data.type = string(player, "type");
		data.ehp = number(player, "ehp");
		data.ttm = number(player, "ttm");
	}

	/**
	 * XP datapoints: [{"value": 19314798, "rank": 804785, "date": "2023-06-15T06:45:08.867Z"}, ...]
	 */
	static List<Point> readTimeline(JsonElement json)
	{
		List<Point> points = new ArrayList<>();
		if (json == null || !json.isJsonArray())
		{
			return points;
		}
		for (JsonElement element : json.getAsJsonArray())
		{
			if (!element.isJsonObject())
			{
				continue;
			}
			String date = string(element.getAsJsonObject(), "date");
			double value = number(element.getAsJsonObject(), "value");
			if (date == null || value < 0)
			{
				continue;
			}
			try
			{
				points.add(new Point(Instant.parse(date).toEpochMilli(), (long) value));
			}
			catch (DateTimeParseException e)
			{
				log.debug("Unreadable date {}", date);
			}
		}
		points.sort(Comparator.comparingLong(point -> point.time));
		return points;
	}

	static Gain readGain(String period, JsonElement json)
	{
		Gain gain = new Gain();
		gain.period = period;

		JsonObject overall = path(json, "data", "skills", "overall", "experience");
		gain.xp = Math.max(0, (long) number(overall, "gained"));
		return gain;
	}

	private static JsonObject path(JsonElement json, String... keys)
	{
		JsonObject current = json != null && json.isJsonObject() ? json.getAsJsonObject() : null;
		for (String key : keys)
		{
			current = object(current, key);
		}
		return current;
	}

	private static JsonObject object(JsonObject parent, String key)
	{
		if (parent == null || !parent.has(key) || !parent.get(key).isJsonObject())
		{
			return null;
		}
		return parent.getAsJsonObject(key);
	}

	private static String string(JsonObject parent, String key)
	{
		if (parent == null || !parent.has(key) || parent.get(key).isJsonNull())
		{
			return null;
		}
		return parent.get(key).getAsString();
	}

	private static double number(JsonObject parent, String key)
	{
		if (parent == null || !parent.has(key) || !parent.get(key).isJsonPrimitive())
		{
			return 0;
		}
		try
		{
			return parent.get(key).getAsDouble();
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}
}
