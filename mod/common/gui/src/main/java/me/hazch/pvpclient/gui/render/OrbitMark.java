package me.hazch.pvpclient.gui.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;

/**
 * The Orbit client logo, a ring with a moon cut into its top right, as two white masks so each part takes its own
 * colour. Same geometry as {@code mod/legacy/modules/brand/tools/GenerateBrandAssets.java}; change both together.
 */
public enum OrbitMark {
	RING,
	MOON;

	/** On a 256 grid centred at 0; below 40 px the ring and moon thicken so they survive small sizes. */
	private static final double RADIUS = 88;
	private static final double SMALL_BELOW_PX = 40;
	private static final int WHITE = 0x00FFFFFF;

	/** White ARGB pixels, {@code size} by {@code size}, the ring's outer edge touching the sides. */
	public int[] pixels(int size) {
		if (size < 1) {
			throw new IllegalArgumentException("size must be positive: " + size);
		}
		boolean small = size < SMALL_BELOW_PX;
		double stroke = small ? 36 : 28;
		double moonRadius = small ? 32 : 24;
		double gap = small ? 12 : 8;
		double moonX = RADIUS * Math.cos(Math.toRadians(45));
		double moonY = -RADIUS * Math.sin(Math.toRadians(45));

		Shape shape;
		if (this == RING) {
			Area ring = new Area(circle(0, 0, RADIUS + stroke / 2));
			ring.subtract(new Area(circle(0, 0, RADIUS - stroke / 2)));
			ring.subtract(new Area(circle(moonX, moonY, moonRadius + gap)));
			shape = ring;
		} else {
			shape = circle(moonX, moonY, moonRadius);
		}

		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			graphics.setColor(Color.WHITE);
			double scale = size / 2.0 / (RADIUS + stroke / 2);
			graphics.translate(size / 2.0, size / 2.0);
			graphics.scale(scale, scale);
			graphics.fill(shape);
		} finally {
			graphics.dispose();
		}
		int[] pixels = image.getRGB(0, 0, size, size, null, 0, size);
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = (pixels[i] & 0xFF000000) | WHITE;
		}
		return pixels;
	}

	private static Shape circle(double cx, double cy, double r) {
		return new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2);
	}
}
