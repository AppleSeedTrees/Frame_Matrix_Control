package com.appleseedtrees.framematrix;

/** Where frames from apps on the local API go. */
public interface FrameSink
{
	void submit(Frame frame);

	/** The app is shutting down or logged out. */
	void clear();
}
