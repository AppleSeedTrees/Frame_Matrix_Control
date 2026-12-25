package com.appleseedtrees.framematrix;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays the made-in-code sounds through the computer's speakers, on its own
 * thread. One sound at a time; a new one stops the last. Without a sound
 * device it stays quiet and says so in {@link #status()}.
 */
final class SoundPlayer implements SoundOutput, AutoCloseable
{
	private static final Logger log = Logger.getLogger(SoundPlayer.class.getName());
	private static final AudioFormat FORMAT = new AudioFormat(SoundSynth.RATE, 16, 1, true, false);
	/** Samples written per step, about 50 ms, so stop and volume act quickly. */
	private static final int CHUNK = SoundSynth.RATE / 20;

	private final IntSupplier volume;
	private final Map<AlarmSound, float[]> cache = new EnumMap<>(AlarmSound.class);
	private Thread thread;
	private volatile boolean stopping;
	private volatile String status = "Sound: ready";

	/** @param volume 0..100 */
	SoundPlayer(IntSupplier volume)
	{
		this.volume = volume;
	}

	String status()
	{
		return status;
	}

	private synchronized float[] samples(AlarmSound sound)
	{
		return cache.computeIfAbsent(sound, SoundSynth::render);
	}

	@Override
	public synchronized void play(AlarmSound sound, boolean loop)
	{
		stop();
		if (sound == null || sound == AlarmSound.NONE || sound == AlarmSound.MATCH)
		{
			return;
		}
		float[] clip = samples(sound);
		stopping = false;
		Thread t = new Thread(() -> run(clip, loop), "sound");
		t.setDaemon(true);
		thread = t;
		t.start();
	}

	private void run(float[] clip, boolean loop)
	{
		try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT))
		{
			line.open(FORMAT, CHUNK * 4);
			line.start();
			byte[] bytes = new byte[CHUNK * 2];
			do
			{
				for (int at = 0; at < clip.length && !stopping; at += CHUNK)
				{
					int n = Math.min(CHUNK, clip.length - at);
					double gain = Math.max(0, Math.min(100, volume.getAsInt())) / 100.0;
					// Perceived loudness follows a curve: half the slider is about a quarter the power.
					gain = gain * gain;
					for (int i = 0; i < n; i++)
					{
						int v = (int) Math.round(clip[at + i] * gain * 32767);
						bytes[2 * i] = (byte) v;
						bytes[2 * i + 1] = (byte) (v >> 8);
					}
					line.write(bytes, 0, n * 2);
				}
			}
			while (loop && !stopping);
			if (!stopping)
			{
				line.drain();
			}
			line.stop();
			status = "Sound: ready";
		}
		catch (Exception | LinkageError e)
		{
			status = "Sound: no sound device to play on";
			log.log(Level.FINE, "Couldn't play a sound", e);
		}
	}

	@Override
	public synchronized void stop()
	{
		stopping = true;
		Thread t = thread;
		thread = null;
		if (t != null)
		{
			t.interrupt();
		}
	}

	/** Whether a sound is playing now. */
	synchronized boolean playing()
	{
		return thread != null && thread.isAlive();
	}

	@Override
	public void close()
	{
		stop();
	}
}
