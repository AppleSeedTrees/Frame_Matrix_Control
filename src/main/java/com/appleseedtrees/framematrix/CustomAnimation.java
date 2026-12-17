package com.appleseedtrees.framematrix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An animation the user drew in the animation maker: frames of 9x34 levels,
 * how long each frame shows, and whether it loops or bounces. Saved as a small
 * text file, one line per row, so it can be read, shared or edited by hand.
 */
public final class CustomAnimation implements Playable
{
	/** The first line of every saved animation. */
	static final String HEADER = "frame-matrix-animation 1";
	public static final int MIN_FRAME_MS = 20;
	public static final int MAX_FRAME_MS = 5000;
	public static final int DEFAULT_FRAME_MS = 150;
	public static final int MAX_FRAMES = 500;
	public static final int MAX_NAME = 40;

	private final String name;
	private final int frameMs;
	private final Playback playback;
	private final List<byte[]> frames;

	public CustomAnimation(String name, int frameMs, Playback playback, List<byte[]> frames)
	{
		this.name = cleanName(name);
		this.frameMs = Math.max(MIN_FRAME_MS, Math.min(MAX_FRAME_MS, frameMs));
		this.playback = playback == null ? Playback.LOOP : playback;
		List<byte[]> copy = new ArrayList<>();
		for (byte[] f : frames)
		{
			if (f.length != Frame.PIXELS)
			{
				throw new IllegalArgumentException("A frame has " + f.length + " pixels, not " + Frame.PIXELS);
			}
			copy.add(f.clone());
			if (copy.size() == MAX_FRAMES)
			{
				break;
			}
		}
		if (copy.isEmpty())
		{
			copy.add(new byte[Frame.PIXELS]);
		}
		this.frames = Collections.unmodifiableList(copy);
	}

	/** A name that is safe to show and to save: one line, trimmed, not too long, never empty. */
	static String cleanName(String name)
	{
		String n = name == null ? "" : name.replaceAll("[\\p{Cntrl}]", " ").trim().replaceAll("\\s+", " ");
		if (n.length() > MAX_NAME)
		{
			n = n.substring(0, MAX_NAME).trim();
		}
		return n.isEmpty() ? "Untitled" : n;
	}

	public String name()
	{
		return name;
	}

	public int frameMs()
	{
		return frameMs;
	}

	public Playback playback()
	{
		return playback;
	}

	public int frameCount()
	{
		return frames.size();
	}

	/** A copy of one frame. */
	public byte[] frame(int i)
	{
		return frames.get(i).clone();
	}

	/** Which frame shows at this play time. */
	public int frameIndexAt(double seconds)
	{
		long step = (long) Math.floor(seconds * 1000 / frameMs);
		return playback.frameAt(step, frames.size());
	}

	/** Both modules play the same drawing. */
	@Override
	public byte[] render(double seconds, Side side)
	{
		return frames.get(frameIndexAt(seconds)).clone();
	}

	@Override
	public String toString()
	{
		return name;
	}

	/** The saved form: a short header, then each frame as 34 rows of 9 levels (0 to 255). */
	public String write()
	{
		StringBuilder sb = new StringBuilder();
		sb.append(HEADER).append('\n');
		sb.append("name: ").append(name).append('\n');
		sb.append("frame-ms: ").append(frameMs).append('\n');
		sb.append("playback: ").append(playback.name().toLowerCase()).append('\n');
		for (byte[] f : frames)
		{
			sb.append("frame\n");
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				for (int x = 0; x < Frame.WIDTH; x++)
				{
					if (x > 0)
					{
						sb.append(' ');
					}
					sb.append(f[Frame.index(x, y)] & 0xFF);
				}
				sb.append('\n');
			}
		}
		return sb.toString();
	}

	/** Read the saved form back. Rows that are short or missing are dark; levels outside 0..255 are clamped. */
	public static CustomAnimation read(String text)
	{
		String[] lines = text.replace("\r", "").split("\n");
		if (lines.length == 0 || !lines[0].trim().equals(HEADER))
		{
			throw new IllegalArgumentException("Not a Frame Matrix Control animation");
		}
		String name = "Untitled";
		int frameMs = DEFAULT_FRAME_MS;
		Playback playback = Playback.LOOP;
		List<byte[]> frames = new ArrayList<>();
		byte[] current = null;
		int row = 0;
		for (int i = 1; i < lines.length; i++)
		{
			String line = lines[i].trim();
			if (line.isEmpty() || line.startsWith("#"))
			{
				continue;
			}
			if (line.equals("frame"))
			{
				if (frames.size() == MAX_FRAMES)
				{
					break;
				}
				current = new byte[Frame.PIXELS];
				frames.add(current);
				row = 0;
			}
			else if (current == null)
			{
				int colon = line.indexOf(':');
				if (colon < 0)
				{
					continue;
				}
				String key = line.substring(0, colon).trim().toLowerCase();
				String value = line.substring(colon + 1).trim();
				if (key.equals("name"))
				{
					name = value;
				}
				else if (key.equals("frame-ms"))
				{
					try
					{
						frameMs = Integer.parseInt(value);
					}
					catch (NumberFormatException e)
					{
						// Keep the default.
					}
				}
				else if (key.equals("playback"))
				{
					playback = Playback.parse(value, Playback.LOOP);
				}
			}
			else if (row < Frame.HEIGHT)
			{
				String[] cells = line.split("\\s+");
				for (int x = 0; x < Math.min(Frame.WIDTH, cells.length); x++)
				{
					int v;
					try
					{
						v = Integer.parseInt(cells[x]);
					}
					catch (NumberFormatException e)
					{
						v = 0;
					}
					current[Frame.index(x, row)] = (byte) Math.max(0, Math.min(255, v));
				}
				row++;
			}
		}
		return new CustomAnimation(name, frameMs, playback, frames);
	}
}
