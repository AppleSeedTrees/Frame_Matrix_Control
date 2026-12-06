package com.appleseedtrees.framematrix;

import java.io.IOException;

/** A byte pipe to one module. Lets tests swap in a fake. */
public interface SerialLink
{
	void write(byte[] data) throws IOException;

	/** Read up to {@code max} bytes, waiting at most {@code timeoutMs}. */
	byte[] read(int max, int timeoutMs) throws IOException;

	String name();

	void close();
}
