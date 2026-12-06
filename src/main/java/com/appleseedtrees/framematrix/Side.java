package com.appleseedtrees.framematrix;

public enum Side
{
	LEFT,
	RIGHT;

	public String label()
	{
		return name().toLowerCase();
	}
}
