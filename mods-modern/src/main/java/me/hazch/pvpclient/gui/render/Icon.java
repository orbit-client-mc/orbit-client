package me.hazch.pvpclient.gui.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Line icons drawn on a 24-unit grid with a 2-unit round stroke, rasterised with Java2D at the size they are
 * shown (white, coverage in alpha) so they stay sharp at every UI scale.
 */
public enum Icon {
	GAUGE(List.of(line(12, 14, 16, 10), new Arc2D.Double(2, 4, 20, 20, 210, -240, Arc2D.OPEN))),
	SWORD(List.of(polyline(14.5, 17.5, 3, 6, 3, 3, 6, 3, 17.5, 14.5), line(13, 19, 19, 13), line(16, 16, 20, 20),
		line(19, 21, 21, 19))),
	LAYOUT(List.of(new RoundRectangle2D.Double(3, 3, 18, 18, 4, 4), line(3, 9, 21, 9), line(9, 21, 9, 9))),
	ACTIVITY(List.of(polyline(22, 12, 18, 12, 15, 21, 9, 3, 6, 12, 2, 12))),
	SEARCH(List.of(new Ellipse2D.Double(4, 4, 14, 14), line(21, 21, 16.65, 16.65))),
	SLIDERS(List.of(line(4, 6, 14, 6), line(18, 6, 20, 6), new Ellipse2D.Double(14, 4, 4, 4), line(4, 18, 8, 18),
		line(12, 18, 20, 18), new Ellipse2D.Double(8, 16, 4, 4), line(4, 12, 6, 12), line(10, 12, 20, 12),
		new Ellipse2D.Double(6, 10, 4, 4))),
	CLOSE(List.of(line(18, 6, 6, 18), line(6, 6, 18, 18))),
	PLUS(List.of(line(12, 5, 12, 19), line(5, 12, 19, 12))),
	LAYERS(List.of(polyline(12, 3, 22, 8, 12, 13, 2, 8, 12, 3), polyline(2, 13, 12, 18, 22, 13))),
	CHECK(List.of(polyline(4, 12.5, 9.5, 18, 20, 6.5))),
	PENCIL(List.of(polyline(4, 20, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20), line(13.5, 6.5, 17.5, 10.5))),
	TRASH(List.of(line(3, 6, 21, 6), polyline(19, 6, 18, 21, 6, 21, 5, 6), polyline(8, 6, 8, 3, 16, 3, 16, 6),
		line(10, 11, 10, 16), line(14, 11, 14, 16))),
	EYE(List.of(eye(), new Ellipse2D.Double(9, 9, 6, 6))),
	GUIDES(List.of(line(12, 2, 12, 22), line(2, 12, 22, 12), new RoundRectangle2D.Double(7, 7, 10, 10, 3, 3))),
	RESET(List.of(new Arc2D.Double(3, 3, 18, 18, 150, 300, Arc2D.OPEN), polyline(3, 4, 3.8, 8.5, 8.3, 7.7)));

	static final double GRID = 24.0;
	private static final float STROKE = 2.0F;
	private static final int WHITE = 0x00FFFFFF;

	private final List<Shape> shapes;

	Icon(List<Shape> shapes) {
		this.shapes = shapes;
	}

	/** White ARGB pixels, {@code size} by {@code size}. */
	public int[] pixels(int size) {
		if (size < 1) {
			throw new IllegalArgumentException("size must be positive: " + size);
		}
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			graphics.setColor(Color.WHITE);
			graphics.setStroke(new BasicStroke(STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			graphics.transform(AffineTransform.getScaleInstance(size / GRID, size / GRID));
			for (Shape shape : shapes) {
				graphics.draw(shape);
			}
		} finally {
			graphics.dispose();
		}
		int[] pixels = image.getRGB(0, 0, size, size, null, 0, size);
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = (pixels[i] & 0xFF000000) | WHITE;
		}
		return pixels;
	}

	private static Shape line(double x1, double y1, double x2, double y2) {
		return new Line2D.Double(x1, y1, x2, y2);
	}

	/** Almond outline of an eye, 2 to 22 across. */
	private static Shape eye() {
		Path2D.Double path = new Path2D.Double();
		path.moveTo(2, 12);
		path.quadTo(12, 1, 22, 12);
		path.quadTo(12, 23, 2, 12);
		path.closePath();
		return path;
	}

	private static Shape polyline(double... points) {
		Path2D.Double path = new Path2D.Double();
		path.moveTo(points[0], points[1]);
		for (int i = 2; i < points.length; i += 2) {
			path.lineTo(points[i], points[i + 1]);
		}
		return path;
	}
}
