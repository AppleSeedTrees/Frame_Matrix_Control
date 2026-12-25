package com.appleseedtrees.framematrix;

/**
 * Both graphics cards on one module, discrete on top and integrated below, so
 * it is easy to see which one a game or video is using. Each card gets its own
 * 12-row panel drawn in the side's chosen style (flames, dashboard, rain or
 * waterfall), with a tiny "D" above and "I" below.
 *
 * <pre>
 *  rows  0-2   D label
 *  rows  4-15  dGPU panel
 *  rows 18-29  iGPU panel (rows 16-17 stay dark between the two)
 *  rows 31-33  I label
 * </pre>
 *
 * When the discrete card is asleep its panel is dark apart from a dim dotted
 * line along its bottom row, and its label dims, so asleep never looks like a
 * reading of 0.
 *
 * <p>Pure function of its inputs, so it can be tested and previewed.
 */
final class GpuSplit
{
	/** Height of each card's panel. */
	static final int PANEL_ROWS = 12;
	static final int DGPU_TOP = 4;
	static final int IGPU_TOP = 18;
	static final int D_LABEL_TOP = 0;
	static final int I_LABEL_TOP = Frame.HEIGHT - 3;
	static final int LABEL = 120;
	static final int ASLEEP_LABEL = 40;
	static final int ASLEEP_LINE = 45;

	/** One card's reading. */
	static final class Card
	{
		/** Eased load, 0..1. */
		final double fill;
		/** Two-digit readout for the dashboard, or -1 for dashes. */
		final int digits;
		/** No reading: the card is asleep or missing. */
		final boolean off;
		/** Older samples for the waterfall, newest first. */
		final double[] history;

		Card(double fill, int digits, boolean off, double[] history)
		{
			this.fill = fill;
			this.digits = digits;
			this.off = off;
			this.history = history;
		}

		static Card of(double fill)
		{
			return new Card(fill, (int) Math.min(99, Math.round(fill * 100)), false, new double[0]);
		}

		static Card off()
		{
			return new Card(0, -1, true, new double[0]);
		}
	}

	private GpuSplit()
	{
	}

	static byte[] render(Style style, Card dgpu, Card igpu, double seconds)
	{
		return render(style, dgpu, igpu, seconds, seconds);
	}

	/**
	 * @param seconds clock time, for Flames, Rain and Dashboard
	 * @param play    play time from 0, for the animated and drawn bars
	 */
	static byte[] render(Style style, Card dgpu, Card igpu, double seconds, double play)
	{
		byte[] img = new byte[Frame.PIXELS];
		Glyphs.tinyLetter(img, 'D', 3, D_LABEL_TOP, dgpu.off ? ASLEEP_LABEL : LABEL);
		Glyphs.tinyLetter(img, 'I', 3, I_LABEL_TOP, igpu.off ? ASLEEP_LABEL : LABEL);
		if (dgpu.off)
		{
			for (int x = 0; x < Frame.WIDTH; x += 2)
			{
				img[Frame.index(x, DGPU_TOP + PANEL_ROWS - 1)] = (byte) ASLEEP_LINE;
			}
		}
		else
		{
			copy(panel(style, dgpu, seconds, play), img, DGPU_TOP);
		}
		if (!igpu.off)
		{
			// Offset the animation a little so the two panels don't flicker in step.
			copy(panel(style, igpu, seconds + 7.3, play + 7.3), img, IGPU_TOP);
		}
		return img;
	}

	/** One card drawn in rows 0 .. PANEL_ROWS - 1 of a fresh image. */
	static byte[] panel(Style style, Card card, double seconds)
	{
		return panel(style, card, seconds, seconds);
	}

	static byte[] panel(Style style, Card card, double seconds, double play)
	{
		switch (style)
		{
			case HELIX:
			case CLOUDS:
			case STRIPES:
			case PLASMA:
			case WAVES:
				return AnimatedBar.render(style.animation(), card.fill, play, Side.LEFT, PANEL_ROWS);
			case FIZZ:
			case LIGHTNING:
			case EQUALIZER:
			case STARFIELD:
			case VINE:
				return ExtraBars.render(style, card.fill, play, Side.LEFT, PANEL_ROWS);
			case PILLAR:
			case SEGMENTS:
			case THERMOMETER:
			case GLASS_TUBE:
			case GRADIENT:
			case BRICKS:
			case DOTS:
			case ZONES:
			case COLUMN_3D:
			case TOWER:
				return StaticBars.render(style, card.fill, PANEL_ROWS);
			case FLAMES:
				return FlameBar.render(card.fill, seconds, PANEL_ROWS);
			case RAIN:
				return RainBar.render(card.fill, seconds, PANEL_ROWS);
			case WATERFALL:
				return WaterfallBar.render(card.fill, card.history, PANEL_ROWS);
			case DASHBOARD:
			default:
				return DashMeter.renderShort(card.fill, card.digits, seconds, PANEL_ROWS);
		}
	}

	private static void copy(byte[] panel, byte[] img, int top)
	{
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < PANEL_ROWS; y++)
			{
				img[Frame.index(x, top + y)] = panel[Frame.index(x, y)];
			}
		}
	}
}
