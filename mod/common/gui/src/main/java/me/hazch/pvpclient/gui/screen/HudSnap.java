package me.hazch.pvpclient.gui.screen;

import java.util.List;

/**
 * Snapping of a dragged HUD element along one axis: its start, centre or end jumps to the nearest guide line when
 * it is within the threshold. Pure arithmetic in GUI pixels.
 */
public final class HudSnap {

	/** What a guide line is, which decides how it is drawn. */
	enum Kind {
		/** Edge of the screen or the margin inside it. */
		SCREEN,
		/** Centre of the screen (also the crosshair). */
		CENTER,
		/** Hotbar and the hearts/food row above it. */
		HOTBAR,
		/** Edge or centre of another element. */
		ELEMENT
	}

	/**
	 * A guide at {@code value} on this axis, covering {@code from}..{@code to} on the other axis (the extent of the
	 * thing it belongs to, so a guide to another element is drawn between the two).
	 */
	public record Line(float value, float from, float to, Kind kind) {
	}

	/** Where the element starts after snapping and the guide it snapped to, or null. */
	public record Result(float start, Line line) {
		boolean snapped() {
			return line != null;
		}
	}

	private static final float HALF = 0.5F;

	private HudSnap() {
	}

	public static Result snap(float start, float size, List<Line> lines, float threshold) {
		float[] points = {start, start + size * HALF, start + size};
		float best = threshold;
		float bestStart = start;
		Line snappedTo = null;
		for (Line line : lines) {
			for (float point : points) {
				float distance = Math.abs(line.value() - point);
				if (distance < best || distance == best && snappedTo == null) {
					best = distance;
					bestStart = start + (line.value() - point);
					snappedTo = line;
				}
			}
		}
		return new Result(bestStart, snappedTo);
	}
}
