package com.appleseedtrees.framematrix;

/** Anything a side or the lock screen can play: a built-in animation or one the user drew. */
public interface Playable
{
	/** The frame to show at this play time, levels 0..255. */
	byte[] render(double seconds, Side side);
}
