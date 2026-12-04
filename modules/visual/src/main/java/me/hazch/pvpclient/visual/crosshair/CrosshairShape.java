package me.hazch.pvpclient.visual.crosshair;

import java.util.ArrayList;
import java.util.List;

/**
 * The rectangles of a crosshair, in GUI pixels relative to the centre of the screen. Pure geometry, so it can be
 * tested without a window.
 */
public final class CrosshairShape {

	private static final int MIN_DOT = 2;

	/** A filled rectangle; x and y are its top-left corner. */
	public record Rect(int x, int y, int width, int height) {

		Rect grown(int by) {
			return new Rect(x - by, y - by, width + 2 * by, height + 2 * by);
		}
	}

	private CrosshairShape() {
	}

	/**
	 * @param size length of each arm, or half of the side of the square
	 * @param thickness width of the lines
	 * @param gap empty space between the centre and the start of each arm
	 */
	public static List<Rect> rects(CrosshairStyle style, int size, int thickness, int gap) {
		List<Rect> rects = new ArrayList<>();
		switch (style) {
			case CROSS -> arms(rects, size, thickness, gap, true);
			case CROSS_DOT -> {
				arms(rects, size, thickness, gap, true);
				rects.add(dot(thickness));
			}
			case T_SHAPE -> arms(rects, size, thickness, gap, false);
			case DOT -> rects.add(dot(Math.max(thickness, MIN_DOT)));
			case SQUARE -> square(rects, size + gap, thickness);
		}
		return rects;
	}

	/** The same rectangles one pixel larger on every side, for a dark outline drawn behind the shape. */
	public static List<Rect> outline(List<Rect> rects) {
		return rects.stream().map(rect -> rect.grown(1)).toList();
	}

	private static void arms(List<Rect> out, int size, int thickness, int gap, boolean top) {
		int half = thickness / 2;
		int reach = gap + (thickness - half);
		out.add(new Rect(-half, reach, thickness, size));
		out.add(new Rect(-reach - size + 1, -half, size, thickness));
		out.add(new Rect(reach, -half, size, thickness));
		if (top) {
			out.add(new Rect(-half, -reach - size + 1, thickness, size));
		}
	}

	private static void square(List<Rect> out, int radius, int thickness) {
		int side = 2 * radius + 1;
		out.add(new Rect(-radius, -radius, side, thickness));
		out.add(new Rect(-radius, radius - thickness + 1, side, thickness));
		out.add(new Rect(-radius, -radius + thickness, thickness, side - 2 * thickness));
		out.add(new Rect(radius - thickness + 1, -radius + thickness, thickness, side - 2 * thickness));
	}

	private static Rect dot(int side) {
		int half = side / 2;
		return new Rect(-half, -half, side, side);
	}
}
