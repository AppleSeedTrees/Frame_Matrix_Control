package com.appleseedtrees.framematrix;

/** Live PC readings that built-in displays draw from. */
public interface SystemStats
{
	Reading read(Metric metric);
}
