package com.appleseedtrees.framematrix;

import java.time.LocalTime;

/** Draws the time as hours over minutes, with a seconds bar along the bottom. */
final class ClockFace
{
	private ClockFace()
	{
	}

	static byte[] render(LocalTime time)
	{
		byte[] img = new byte[Frame.PIXELS];
		Digits.drawPair(img, time.getHour(), 4, 2, 255);
		Digits.drawPair(img, time.getMinute(), 18, 2, 255);
		int lit = time.getSecond() * Frame.WIDTH / 60;
		for (int x = 0; x <= lit && x < Frame.WIDTH; x++)
		{
			img[Frame.index(x, Frame.HEIGHT - 2)] = (byte) 90;
		}
		return img;
	}
}
