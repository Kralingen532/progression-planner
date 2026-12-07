package com.progressionplanner;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ScheduledExecutorService;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;
import lombok.extern.slf4j.Slf4j;

/**
 * The celebration sounds: a short fanfare when a goal is reached, a bigger one when the whole plan is done. They are
 * made for this plugin (tools/make_sounds.py) and played on RuneLite's background thread, never on the game's. A new
 * sound stops the one still playing, so reaching the last goal plays only the plan's fanfare.
 */
@Slf4j
final class CelebrationSound
{
	static final String GOAL = "goal_reached.wav";
	static final String PLAN = "plan_completed.wav";
	// How loud the sounds play, from 0 to 100
	static final int VOLUME = 60;

	private final ScheduledExecutorService executor;
	private Clip playing;

	CelebrationSound(ScheduledExecutorService executor)
	{
		this.executor = executor;
	}

	/**
	 * Plays a sound at a volume from 0 to 100 (0 plays nothing).
	 */
	void play(String sound, int volume)
	{
		if (volume <= 0)
		{
			return;
		}
		executor.execute(() -> start(sound, volume));
	}

	/**
	 * Stops a sound that is still playing (when the plugin stops).
	 */
	void stop()
	{
		executor.execute(this::stopPlaying);
	}

	private synchronized void start(String sound, int volume)
	{
		stopPlaying();
		try (InputStream resource = CelebrationSound.class.getResourceAsStream(sound))
		{
			if (resource == null)
			{
				log.warn("Sound {} is missing", sound);
				return;
			}
			try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(resource)))
			{
				Clip clip = AudioSystem.getClip();
				clip.open(audio);
				setVolume(clip, volume);
				clip.addLineListener(event ->
				{
					if (event.getType() == LineEvent.Type.STOP)
					{
						clip.close();
					}
				});
				playing = clip;
				clip.start();
			}
		}
		catch (IOException | UnsupportedAudioFileException | LineUnavailableException | RuntimeException e)
		{
			// No sound device, or it is busy: no sound, nothing else goes wrong
			log.debug("Could not play {}", sound, e);
		}
	}

	private synchronized void stopPlaying()
	{
		if (playing != null)
		{
			playing.stop();
			playing.close();
			playing = null;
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

	private static void setVolume(Clip clip, int volume)
	{
		if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN))
		{
			FloatControl control = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
			control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), gain(volume))));
		}
	}
}
