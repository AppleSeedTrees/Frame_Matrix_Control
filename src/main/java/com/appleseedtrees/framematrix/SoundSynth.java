package com.appleseedtrees.framematrix;

import java.util.Random;

/**
 * Makes each alarm sound from sine waves and filtered noise. A sound is one
 * loop, a few seconds long, that starts and ends in silence so it repeats
 * without a click. Same input, same samples: nothing depends on the time.
 */
final class SoundSynth
{
	static final int RATE = 44_100;

	private SoundSynth()
	{
	}

	/** One loop of the sound, samples in -1..1 at {@link #RATE}. */
	static float[] render(AlarmSound sound)
	{
		float[] out;
		switch (sound)
		{
			case BELL:
				out = bell();
				break;
			case BEEPS:
				out = beeps();
				break;
			case SOFT_PULSE:
				out = softPulse();
				break;
			case DROPS:
				out = drops();
				break;
			case WAVES:
				out = waves();
				break;
			case SWELL:
				out = swell();
				break;
			case WIND:
				out = wind();
				break;
			case UFO:
				out = ufo();
				break;
			case ARPEGGIO:
				out = arpeggio();
				break;
			case BUBBLES:
				out = bubbles();
				break;
			case CHIME:
			default:
				out = chime();
				break;
		}
		edges(out, 0.01);
		normalize(out, 0.8f);
		return out;
	}

	private static float[] buffer(double seconds)
	{
		return new float[(int) Math.round(seconds * RATE)];
	}

	/** A note that rings and dies away, added into {@code out} from {@code start} seconds. */
	private static void ring(float[] out, double start, double freq, double decay, double gain, double[] partials, double[] weights)
	{
		int from = (int) (start * RATE);
		for (int i = from; i < out.length; i++)
		{
			double t = (i - from) / (double) RATE;
			double env = Math.exp(-t / decay) * Math.min(1, t / 0.004);
			if (t > 0.01 && env < 1e-4)
			{
				break;
			}
			double v = 0;
			for (int k = 0; k < partials.length; k++)
			{
				v += weights[k] * Math.sin(2 * Math.PI * freq * partials[k] * t) * Math.exp(-t * k * 0.6 / decay);
			}
			out[i] += (float) (gain * env * v);
		}
	}

	/** Two soft notes, high then lower, like a doorbell. */
	static float[] chime()
	{
		float[] out = buffer(2.8);
		double[] p = {1, 2, 3};
		double[] w = {1, 0.35, 0.12};
		ring(out, 0.05, 1318.5, 0.55, 0.6, p, w);
		ring(out, 0.55, 1046.5, 0.8, 0.6, p, w);
		return out;
	}

	/** A struck bell: partials that aren't whole multiples, as in a real bell. */
	static float[] bell()
	{
		float[] out = buffer(3.5);
		ring(out, 0.02, 523.25, 1.1, 0.7, new double[] {1, 2.76, 5.4, 8.93}, new double[] {1, 0.5, 0.25, 0.12});
		return out;
	}

	/** The classic three quick beeps, then a pause. */
	static float[] beeps()
	{
		float[] out = buffer(1.3);
		for (int b = 0; b < 3; b++)
		{
			int from = (int) ((0.05 + b * 0.22) * RATE);
			int len = (int) (0.12 * RATE);
			for (int i = 0; i < len; i++)
			{
				double t = i / (double) RATE;
				double env = Math.min(1, Math.min(i, len - i) / (0.005 * RATE));
				out[from + i] += (float) (0.5 * env * Math.sin(2 * Math.PI * 880 * t));
			}
		}
		return out;
	}

	/** A gentle tone that fades in and out. */
	static float[] softPulse()
	{
		float[] out = buffer(2.4);
		for (int i = 0; i < out.length; i++)
		{
			double t = i / (double) RATE;
			double env = Math.pow(Math.sin(Math.PI * t / 2.4), 2);
			out[i] = (float) (0.5 * env * (Math.sin(2 * Math.PI * 440 * t) + 0.3 * Math.sin(2 * Math.PI * 880 * t)));
		}
		return out;
	}

	/** Water drops: short "plinks" that rise in pitch, each with a faint echo. */
	static float[] drops()
	{
		float[] out = buffer(3.0);
		double[] at = {0.1, 0.75, 1.1, 1.9, 2.3};
		double[] pitch = {700, 950, 600, 820, 1050};
		for (int d = 0; d < at.length; d++)
		{
			for (int echo = 0; echo < 3; echo++)
			{
				double start = at[d] + echo * 0.12;
				double gain = 0.6 * Math.pow(0.35, echo);
				int from = (int) (start * RATE);
				double phase = 0;
				for (int i = from; i < out.length && i < from + 0.25 * RATE; i++)
				{
					double t = (i - from) / (double) RATE;
					double f = pitch[d] * (1 + 1.2 * Math.min(1, t / 0.04));
					phase += 2 * Math.PI * f / RATE;
					out[i] += (float) (gain * Math.exp(-t / 0.05) * Math.sin(phase));
				}
			}
		}
		return out;
	}

	/** Noise smoothed by a simple low-pass filter; lower {@code a} is darker. */
	private static float[] noise(int length, double a, long seed)
	{
		Random r = new Random(seed);
		float[] out = new float[length];
		double y = 0;
		for (int i = 0; i < length; i++)
		{
			y += a * ((r.nextDouble() * 2 - 1) - y);
			out[i] = (float) y;
		}
		return out;
	}

	/** Waves on a shore: rumbling noise that swells in and drains away. */
	static float[] waves()
	{
		float[] out = buffer(7.0);
		float[] low = noise(out.length, 0.02, 11);
		float[] hiss = noise(out.length, 0.25, 12);
		for (int i = 0; i < out.length; i++)
		{
			double t = i / (double) RATE;
			double swell = Math.pow(Math.sin(Math.PI * t / 7.0), 2);
			double crest = Math.pow(Math.max(0, Math.sin(Math.PI * (t - 1.5) / 4.0)), 4);
			out[i] = (float) (swell * (3.0 * low[i] + 0.35 * crest * hiss[i]));
		}
		return out;
	}

	/** A soft chord that swells up and fades. */
	static float[] swell()
	{
		float[] out = buffer(6.0);
		double[] notes = {220, 277.18, 329.63, 440};
		for (int i = 0; i < out.length; i++)
		{
			double t = i / (double) RATE;
			double env = Math.pow(Math.sin(Math.PI * t / 6.0), 2);
			double v = 0;
			for (int k = 0; k < notes.length; k++)
			{
				// A slight detune makes it shimmer.
				v += Math.sin(2 * Math.PI * notes[k] * t) + 0.5 * Math.sin(2 * Math.PI * notes[k] * 1.003 * t);
			}
			out[i] = (float) (0.2 * env * v);
		}
		return out;
	}

	/** Wind: noise whose brightness rises and falls. */
	static float[] wind()
	{
		float[] out = buffer(6.0);
		Random r = new Random(21);
		double y = 0;
		double y2 = 0;
		for (int i = 0; i < out.length; i++)
		{
			double t = i / (double) RATE;
			double gust = 0.5 + 0.5 * Math.sin(2 * Math.PI * t / 6.0 - Math.PI / 2);
			double a = 0.01 + 0.05 * gust;
			y += a * ((r.nextDouble() * 2 - 1) - y);
			y2 += a * (y - y2);
			out[i] = (float) (Math.pow(Math.sin(Math.PI * t / 6.0), 2) * y2 * (0.5 + gust));
		}
		return out;
	}

	/** A flying saucer: a wobbling theremin-like tone that glides up and back down. */
	static float[] ufo()
	{
		float[] out = buffer(4.0);
		double phase = 0;
		for (int i = 0; i < out.length; i++)
		{
			double t = i / (double) RATE;
			double glide = 600 + 300 * Math.sin(Math.PI * t / 4.0);
			double f = glide + 35 * Math.sin(2 * Math.PI * 7 * t);
			phase += 2 * Math.PI * f / RATE;
			double warble = 0.75 + 0.25 * Math.sin(2 * Math.PI * 3 * t);
			double env = Math.min(1, Math.min(t / 0.3, (4.0 - t) / 0.3));
			out[i] = (float) (0.5 * env * warble * (Math.sin(phase) + 0.15 * Math.sin(2 * phase)));
		}
		return out;
	}

	/** Soft plucked notes going up and down a chord, like the helix turning. */
	static float[] arpeggio()
	{
		float[] out = buffer(2.4);
		double[] notes = {523.25, 659.25, 783.99, 1046.5, 783.99, 659.25};
		for (int n = 0; n < notes.length; n++)
		{
			ring(out, 0.02 + n * 0.36, notes[n], 0.35, 0.45, new double[] {1, 2}, new double[] {1, 0.2});
		}
		return out;
	}

	/** Fizz: many tiny bubbles popping, each a quick rising blip. */
	static float[] bubbles()
	{
		float[] out = buffer(3.0);
		Random r = new Random(31);
		for (int b = 0; b < 70; b++)
		{
			double start = 0.05 + r.nextDouble() * 2.8;
			double f0 = 900 + r.nextDouble() * 1800;
			double gain = 0.15 + 0.2 * r.nextDouble();
			int from = (int) (start * RATE);
			double phase = 0;
			for (int i = from; i < out.length && i < from + 0.03 * RATE; i++)
			{
				double t = (i - from) / (double) RATE;
				phase += 2 * Math.PI * f0 * (1 + t * 25) / RATE;
				out[i] += (float) (gain * Math.exp(-t / 0.008) * Math.sin(phase));
			}
		}
		return out;
	}

	/** Fade the first and last {@code seconds}, so a loop never clicks. */
	static void edges(float[] out, double seconds)
	{
		int n = Math.min(out.length / 2, (int) (seconds * RATE));
		for (int i = 0; i < n; i++)
		{
			float k = i / (float) n;
			out[i] *= k;
			out[out.length - 1 - i] *= k;
		}
	}

	/** Scale so the loudest sample is {@code peak}. */
	static void normalize(float[] out, float peak)
	{
		float max = 0;
		for (float v : out)
		{
			max = Math.max(max, Math.abs(v));
		}
		if (max > 0)
		{
			float k = peak / max;
			for (int i = 0; i < out.length; i++)
			{
				out[i] *= k;
			}
		}
	}
}
