package com.appleseedtrees.framematrix;

/** Two readings on one module: two flame-topped bars, 4 columns each, with a gap between them. */
final class CompactBars
{
	static final int BAR_WIDTH = 4;
	static final int LEFT_X = 0;
	static final int RIGHT_X = Frame.WIDTH - BAR_WIDTH;

	private CompactBars()
	{
	}

	static byte[] render(double first, double second, double seconds)
	{
		byte[] img = new byte[Frame.PIXELS];
		FlameBar.renderInto(img, LEFT_X, BAR_WIDTH, first, seconds, false);
		FlameBar.renderInto(img, RIGHT_X, BAR_WIDTH, second, seconds, false);
		return img;
	}
}
