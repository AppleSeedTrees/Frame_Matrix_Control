package com.appleseedtrees.framematrix;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The animation being drawn in the animation maker: its frames, which one is
 * open, and an undo history. Kept apart from the window so it can be tested.
 */
final class AnimationDraft
{
	private static final int UNDO_LIMIT = 100;

	private String name;
	private int frameMs;
	private Playback playback;
	private List<byte[]> frames = new ArrayList<>();
	private int current;
	private boolean dirty;
	private final Deque<State> undo = new ArrayDeque<>();
	private final Deque<State> redo = new ArrayDeque<>();

	private static final class State
	{
		final List<byte[]> frames;
		final int current;

		State(List<byte[]> frames, int current)
		{
			this.frames = copy(frames);
			this.current = current;
		}
	}

	AnimationDraft()
	{
		this(new CustomAnimation("", CustomAnimation.DEFAULT_FRAME_MS, Playback.LOOP, List.of(new byte[Frame.PIXELS])));
		name = "";
	}

	AnimationDraft(CustomAnimation from)
	{
		name = from.name();
		frameMs = from.frameMs();
		playback = from.playback();
		for (int i = 0; i < from.frameCount(); i++)
		{
			frames.add(from.frame(i));
		}
	}

	private static List<byte[]> copy(List<byte[]> frames)
	{
		List<byte[]> out = new ArrayList<>();
		for (byte[] f : frames)
		{
			out.add(f.clone());
		}
		return out;
	}

	/** The animation as it would be saved. */
	CustomAnimation build()
	{
		return new CustomAnimation(name, frameMs, playback, frames);
	}

	String name()
	{
		return name;
	}

	void setName(String name)
	{
		if (!name.equals(this.name))
		{
			this.name = name;
			dirty = true;
		}
	}

	int frameMs()
	{
		return frameMs;
	}

	void setFrameMs(int ms)
	{
		ms = Math.max(CustomAnimation.MIN_FRAME_MS, Math.min(CustomAnimation.MAX_FRAME_MS, ms));
		if (ms != frameMs)
		{
			frameMs = ms;
			dirty = true;
		}
	}

	Playback playback()
	{
		return playback;
	}

	void setPlayback(Playback p)
	{
		if (p != playback)
		{
			playback = p;
			dirty = true;
		}
	}

	boolean dirty()
	{
		return dirty;
	}

	void markSaved()
	{
		dirty = false;
	}

	int frameCount()
	{
		return frames.size();
	}

	int current()
	{
		return current;
	}

	void select(int i)
	{
		current = Math.max(0, Math.min(frames.size() - 1, i));
	}

	/** The open frame, for drawing. Don't change it; use the edits below. */
	byte[] frame()
	{
		return frames.get(current);
	}

	/** The frame before the open one, for onion skin, or null on the first frame. */
	byte[] previousFrame()
	{
		return current > 0 ? frames.get(current - 1) : null;
	}

	int level(int x, int y)
	{
		return frame()[Frame.index(x, y)] & 0xFF;
	}

	// --- Edits. Each starts with checkpoint(), so it can be undone. ---

	/**
	 * Save the state before an edit. A brush stroke calls this once when the
	 * mouse goes down, then paints many pixels, so one undo takes back the stroke.
	 */
	void checkpoint()
	{
		undo.push(new State(frames, current));
		while (undo.size() > UNDO_LIMIT)
		{
			undo.removeLast();
		}
		redo.clear();
		dirty = true;
	}

	boolean canUndo()
	{
		return !undo.isEmpty();
	}

	boolean canRedo()
	{
		return !redo.isEmpty();
	}

	void undo()
	{
		if (undo.isEmpty())
		{
			return;
		}
		redo.push(new State(frames, current));
		restore(undo.pop());
	}

	void redo()
	{
		if (redo.isEmpty())
		{
			return;
		}
		undo.push(new State(frames, current));
		restore(redo.pop());
	}

	private void restore(State s)
	{
		frames = copy(s.frames);
		current = Math.min(s.current, frames.size() - 1);
		dirty = true;
	}

	/** Set one pixel; part of a stroke, so no checkpoint of its own. */
	void paint(int x, int y, int level)
	{
		if (x >= 0 && x < Frame.WIDTH && y >= 0 && y < Frame.HEIGHT)
		{
			frame()[Frame.index(x, y)] = (byte) Math.max(0, Math.min(255, level));
		}
	}

	/** Fill the touching area of the same level, like a paint bucket. */
	void fill(int x, int y, int level)
	{
		byte[] f = frame();
		int from = f[Frame.index(x, y)] & 0xFF;
		if (from == level)
		{
			return;
		}
		checkpoint();
		Deque<int[]> todo = new ArrayDeque<>();
		todo.push(new int[] {x, y});
		while (!todo.isEmpty())
		{
			int[] p = todo.pop();
			if (p[0] < 0 || p[0] >= Frame.WIDTH || p[1] < 0 || p[1] >= Frame.HEIGHT)
			{
				continue;
			}
			int i = Frame.index(p[0], p[1]);
			if ((f[i] & 0xFF) != from)
			{
				continue;
			}
			f[i] = (byte) level;
			todo.push(new int[] {p[0] + 1, p[1]});
			todo.push(new int[] {p[0] - 1, p[1]});
			todo.push(new int[] {p[0], p[1] + 1});
			todo.push(new int[] {p[0], p[1] - 1});
		}
	}

	/** Set every pixel of the open frame. */
	void fillAll(int level)
	{
		checkpoint();
		java.util.Arrays.fill(frame(), (byte) level);
	}

	/** Move the whole frame by dx, dy, wrapping round the edges, so nothing is lost. */
	void shift(int dx, int dy)
	{
		checkpoint();
		byte[] f = frame();
		byte[] out = new byte[Frame.PIXELS];
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				int nx = Math.floorMod(x + dx, Frame.WIDTH);
				int ny = Math.floorMod(y + dy, Frame.HEIGHT);
				out[Frame.index(nx, ny)] = f[Frame.index(x, y)];
			}
		}
		frames.set(current, out);
	}

	/** Mirror the open frame left to right. */
	void flip()
	{
		checkpoint();
		byte[] f = frame();
		byte[] out = new byte[Frame.PIXELS];
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				out[Frame.index(Frame.WIDTH - 1 - x, y)] = f[Frame.index(x, y)];
			}
		}
		frames.set(current, out);
	}

	/** A new dark frame after the open one, which becomes the open one. */
	void addFrame()
	{
		if (frames.size() >= CustomAnimation.MAX_FRAMES)
		{
			return;
		}
		checkpoint();
		frames.add(current + 1, new byte[Frame.PIXELS]);
		current++;
	}

	/** A copy of the open frame after it, which becomes the open one. The quickest way to animate. */
	void duplicateFrame()
	{
		if (frames.size() >= CustomAnimation.MAX_FRAMES)
		{
			return;
		}
		checkpoint();
		frames.add(current + 1, frame().clone());
		current++;
	}

	/** Remove the open frame. The last frame can't be removed, only cleared. */
	void deleteFrame()
	{
		checkpoint();
		if (frames.size() == 1)
		{
			java.util.Arrays.fill(frame(), (byte) 0);
			return;
		}
		frames.remove(current);
		current = Math.min(current, frames.size() - 1);
	}

	/** Move the open frame one place earlier (-1) or later (+1). */
	void moveFrame(int by)
	{
		int to = current + by;
		if (to < 0 || to >= frames.size())
		{
			return;
		}
		checkpoint();
		byte[] f = frames.remove(current);
		frames.add(to, f);
		current = to;
	}
}
