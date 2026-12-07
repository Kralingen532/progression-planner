package com.progressionplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedInputStream;
import java.io.InputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.Test;

public class CelebrationSoundTest
{
	@Test
	public void soundsAreBundledAndReadable() throws Exception
	{
		for (String sound : new String[]{CelebrationSound.GOAL, CelebrationSound.PLAN})
		{
			try (InputStream resource = CelebrationSound.class.getResourceAsStream(sound))
			{
				assertNotNull(sound, resource);
				try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(resource)))
				{
					AudioFormat format = audio.getFormat();
					assertEquals(AudioFormat.Encoding.PCM_SIGNED, format.getEncoding());
					assertEquals(16, format.getSampleSizeInBits());
					// Short sounds: a goal about 2 seconds, the plan about 3
					double seconds = audio.getFrameLength() / format.getFrameRate();
					assertTrue(sound + " " + seconds, seconds > 1 && seconds < 4);
				}
			}
		}
	}

	@Test
	public void volumeIsAGainInDecibels()
	{
		assertEquals(0f, CelebrationSound.gain(100), 0.001f);
		assertEquals(-6.02f, CelebrationSound.gain(50), 0.01f);
		assertEquals(-40f, CelebrationSound.gain(1), 0.001f);
		// Out of range values are clamped
		assertEquals(0f, CelebrationSound.gain(150), 0.001f);
	}
}
