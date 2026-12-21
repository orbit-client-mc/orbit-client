package me.hazch.pvpclient.visual.crosshair;

import java.util.List;

/**
 * Remembers the last crosshair shape and its outline, so drawing the same crosshair every frame builds no lists.
 * The shape only changes when a crosshair setting does. Not thread-safe: one instance per render thread.
 */
public final class CrosshairShapeCache {

	/** The rectangles of a shape and of its outline; both lists are immutable. */
	public record Shape(List<CrosshairShape.Rect> rects, List<CrosshairShape.Rect> outline) {
	}

	private CrosshairStyle style;
	private int size;
	private int thickness;
	private int gap;
	private Shape shape;

	/** The shape for these settings, rebuilt only when one of them differs from the previous call. */
	public Shape get(CrosshairStyle style, int size, int thickness, int gap) {
		if (shape == null || style != this.style || size != this.size || thickness != this.thickness || gap != this.gap) {
			List<CrosshairShape.Rect> rects = List.copyOf(CrosshairShape.rects(style, size, thickness, gap));
			shape = new Shape(rects, CrosshairShape.outline(rects));
			this.style = style;
			this.size = size;
			this.thickness = thickness;
			this.gap = gap;
		}
		return shape;
	}
}
