package com.appleseedtrees.framematrix;

/** One reading, ready to draw: how full the bar is, the dashboard's two digits, and words for the window. */
public final class Reading
{
	public static final Reading NONE = new Reading(0, -1, "Waiting for a reading", false);

	/** Bar fill, 0..1. */
	public final double fraction;
	/** Number for the dashboard, 0..99, or -1 to show dashes. */
	public final int digits;
	/** Shown under the side in the window, such as "52 °C". */
	public final String text;
	/** False when this computer has no such sensor. */
	public final boolean available;

	public Reading(double fraction, int digits, String text, boolean available)
	{
		this.fraction = Double.isNaN(fraction) ? 0 : Math.max(0, Math.min(1, fraction));
		this.digits = digits < 0 ? -1 : Math.min(99, digits);
		this.text = text;
		this.available = available;
	}

	public static Reading unavailable(String text)
	{
		return new Reading(0, -1, text, false);
	}
}
