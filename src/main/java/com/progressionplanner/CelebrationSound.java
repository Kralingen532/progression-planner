package com.progressionplanner;

import java.io.IOException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.audio.AudioPlayer;

/**
 * The celebration sounds: a short fanfare when a goal is reached, a bigger one when the whole plan is done. They are
 * made for this plugin (tools/make_sounds.py) and played with RuneLite's AudioPlayer on RuneLite's background thread,
 * never on the game's. Reaching the last goal also completes the plan in the same moment; the sound waits a moment
 * (WAIT_MILLIS) so that only the plan's fanfare plays then, not both on top of each other.
 */
@Slf4j
final class CelebrationSound
{
	static final String GOAL = "goal_reached.wav";
	static final String PLAN = "plan_completed.wav";
	// How loud the sounds play, from 0 to 100
	static final int VOLUME = 60;
	// Time to wait for a plan completed right after a goal; far shorter than a game tick, so it is not noticed
	static final long WAIT_MILLIS = 100;

	private final AudioPlayer audioPlayer;
	private final ScheduledExecutorService executor;
	private String pending;
	private int pendingVolume;
	private ScheduledFuture<?> task;

	CelebrationSound(AudioPlayer audioPlayer, ScheduledExecutorService executor)
	{
		this.audioPlayer = audioPlayer;
		this.executor = executor;
	}

	/**
	 * Plays a sound at a volume from 0 to 100 (0 plays nothing). When the plan's fanfare is asked for while a goal's
	 * is still waiting, only the plan's plays.
	 */
	synchronized void play(String sound, int volume)
	{
		if (volume <= 0)
		{
			return;
		}
		if (pending == null || PLAN.equals(sound))
		{
			pending = sound;
			pendingVolume = volume;
		}
		if (task == null)
		{
			task = executor.schedule(this::playPending, WAIT_MILLIS, TimeUnit.MILLISECONDS);
		}
	}

	/**
	 * Drops a sound that has not started yet (when the plugin stops). A sound already playing is short and ends by
	 * itself.
	 */
	synchronized void stop()
	{
		if (task != null)
		{
			task.cancel(false);
			task = null;
		}
		pending = null;
	}

	/**
	 * The sound waiting to play, or null; for the tests.
	 */
	synchronized String pending()
	{
		return pending;
	}

	private void playPending()
	{
		String sound;
		int volume;
		synchronized (this)
		{
			sound = pending;
			volume = pendingVolume;
			pending = null;
			task = null;
		}
		if (sound == null)
		{
			return;
		}
		try
		{
			audioPlayer.play(CelebrationSound.class, sound, gain(volume));
		}
		catch (IOException | UnsupportedAudioFileException | LineUnavailableException | RuntimeException e)
		{
			// No sound device, or it is busy: no sound, nothing else goes wrong
			log.debug("Could not play {}", sound, e);
		}
	}

	/**
	 * Volume 1 to 100 as a gain in decibels (100 = the sound as made, 50 = about half as loud).
	 */
	static float gain(int volume)
	{
		int clamped = Math.max(1, Math.min(100, volume));
		return (float) (20 * Math.log10(clamped / 100.0));
	}
}
