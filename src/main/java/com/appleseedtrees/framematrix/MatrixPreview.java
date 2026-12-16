package com.appleseedtrees.framematrix;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JComponent;

/** Draws one 9x34 module as a grid of round LEDs, the way the image looks on the laptop. */
final class MatrixPreview extends JComponent
{
	private static final int CELL = 11;
	private static final int PAD = 8;
	private static final Color BACKGROUND = new Color(0x16, 0x16, 0x18);
	private static final Color OFF = new Color(0x2c, 0x2c, 0x30);

	private byte[] image = new byte[Frame.PIXELS];
	private Shading shading = Shading.defaults();

	MatrixPreview()
	{
		Dimension size = new Dimension(Frame.WIDTH * CELL + 2 * PAD, Frame.HEIGHT * CELL + 2 * PAD);
		setPreferredSize(size);
		setMinimumSize(size);
	}

	/** Show an image as the modules show it, with the brightness and contrast they use. */
	void setImage(byte[] image, Shading shading)
	{
		this.image = image;
		this.shading = shading;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int w = Frame.WIDTH * CELL + 2 * PAD;
		int h = Frame.HEIGHT * CELL + 2 * PAD;
		int ox = (getWidth() - w) / 2;
		int oy = (getHeight() - h) / 2;
		g.setColor(BACKGROUND);
		g.fillRoundRect(ox, oy, w, h, 12, 12);
		byte[] img = image;
		Shading sh = shading;
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			for (int y = 0; y < Frame.HEIGHT; y++)
			{
				int level = img[Frame.index(x, y)] & 0xFF;
				g.setColor(level == 0 ? OFF : colorFor(sh.map(level), sh.peak()));
				g.fillOval(ox + PAD + x * CELL + 1, oy + PAD + y * CELL + 1, CELL - 2, CELL - 2);
			}
		}
		g.dispose();
	}

	/**
	 * Lit pixels from dim to full white. The value sent to the module is turned
	 * back into how bright it looks (eyes see light on a gamma curve), relative to
	 * the brightest pixel, so raising Contrast darkens the dim pixels here too.
	 */
	static Color colorFor(int sent, int peak)
	{
		double look = Math.pow(Math.max(0, Math.min(1, sent / (double) Math.max(1, peak))), 1 / 2.2);
		int v = 60 + (int) Math.round(195 * look);
		return new Color(v, v, Math.min(255, v + 10));
	}
}
