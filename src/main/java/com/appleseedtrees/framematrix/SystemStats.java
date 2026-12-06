package com.appleseedtrees.framematrix;

/** Live PC readings that built-in displays draw from. Values are 0..1. */
public interface SystemStats
{
	/** Share of all CPU cores in use. */
	double cpu();

	/** Share of RAM in use. */
	double memory();
}
