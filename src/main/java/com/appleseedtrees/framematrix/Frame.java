package com.appleseedtrees.framematrix;

import java.util.Arrays;

/**
 * One update from the plugin: an image for each side plus display settings.
 *
 * <p>Wire format (see PROTOCOL.md), {@value #SIZE} bytes:
 * <pre>
 *   0  'L'
 *   1  'M'
 *   2  version (1)
 *   3  peak brightness. Ignored in frames from apps: the compositor puts the
 *      Brightness slider's peak here before the frame reaches the modules.
 *   4  flags: bit 0 = swap left and right
 *   5  306 bytes left image, column-major: index = x * 34 + y, x 0..8, y 0..33 (top first)
 * 311  306 bytes right image, same layout
 * </pre>
 * Pixel values are logical levels 0..255; {@link Shading} turns them into LED values.
 */
public final class Frame
{
	public static final int WIDTH = 9;
	public static final int HEIGHT = 34;
	public static final int PIXELS = WIDTH * HEIGHT;
	public static final int HEADER = 5;
	public static final int SIZE = HEADER + 2 * PIXELS;
	public static final int VERSION = 1;

	private final byte[] left;
	private final byte[] right;
	private final int peak;
	private final boolean swap;

	public Frame(byte[] left, byte[] right, int peak, boolean swap)
	{
		if (left.length != PIXELS || right.length != PIXELS)
		{
			throw new IllegalArgumentException("each image must be " + PIXELS + " bytes");
		}
		this.left = left;
		this.right = right;
		this.peak = peak;
		this.swap = swap;
	}

	public static Frame blank()
	{
		return new Frame(new byte[PIXELS], new byte[PIXELS], 0, false);
	}

	public static Frame parse(byte[] data)
	{
		if (data.length != SIZE)
		{
			throw new IllegalArgumentException("expected " + SIZE + " bytes, got " + data.length);
		}
		if (data[0] != 'L' || data[1] != 'M')
		{
			throw new IllegalArgumentException("bad magic");
		}
		if ((data[2] & 0xFF) != VERSION)
		{
			throw new IllegalArgumentException("unsupported version " + (data[2] & 0xFF));
		}
		int peak = data[3] & 0xFF;
		boolean swap = (data[4] & 1) != 0;
		byte[] l = Arrays.copyOfRange(data, HEADER, HEADER + PIXELS);
		byte[] r = Arrays.copyOfRange(data, HEADER + PIXELS, SIZE);
		return new Frame(l, r, peak, swap);
	}

	/** Image for the module on the given side, after applying the swap flag. */
	public byte[] imageFor(Side side)
	{
		boolean wantLeft = side == Side.LEFT;
		if (swap)
		{
			wantLeft = !wantLeft;
		}
		return wantLeft ? left : right;
	}

	public int peak()
	{
		return peak;
	}

	public boolean swap()
	{
		return swap;
	}

	public static int index(int x, int y)
	{
		return x * HEIGHT + y;
	}
}
