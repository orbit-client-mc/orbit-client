package me.hazch.pvpclient.hud.element;

/**
 * Draws the boxes and arrows of the keystrokes with plain rectangles. No two rectangles of a box overlap, since
 * the colours are translucent, except the raised key's highlight, which is meant to lighten its face. The
 * rectangles go into a {@link RectSink}. Render thread only.
 */
public final class KeyPainter {

	/** How far a raised key stands out, and sinks when pressed. */
	private static final int DEPTH = 2;
	private static final int RAISED_SIDE = 0xA0000000;
	private static final int RAISED_LIGHT = 0x30FFFFFF;
	private static final int LINE = 1;
	private static final int ARROW_ROWS = 4;

	/** Which way an arrow points. */
	public enum Direction {
		UP, DOWN, LEFT, RIGHT
	}

	private KeyPainter() {
	}

	/**
	 * @param fill    {@code 0xAARRGGBB} of the inside
	 * @param outline {@code 0xAARRGGBB} of the outline, for {@link KeyStyle#OUTLINE}
	 * @param sunk    whether a raised key is down
	 * @return how far down the label moves
	 */
	public static int box(RectSink rects, KeyStyle style, int x, int y, int width, int height, int fill, int outline, boolean sunk) {
		int right = x + width;
		int bottom = y + height;
		switch (style) {
			case FILLED -> rects.fill(x, y, right, bottom, fill);
			case ROUNDED -> rounded(rects, x, y, right, bottom, fill);
			case OUTLINE -> {
				rects.fill(x + LINE, y + LINE, right - LINE, bottom - LINE, fill);
				rects.fill(x, y, right, y + LINE, outline);
				rects.fill(x, bottom - LINE, right, bottom, outline);
				rects.fill(x, y + LINE, x + LINE, bottom - LINE, outline);
				rects.fill(right - LINE, y + LINE, right, bottom - LINE, outline);
			}
			case RAISED -> {
				int drop = sunk ? DEPTH : 0;
				int faceBottom = bottom - DEPTH + drop;
				rects.fill(x, y + drop, right, faceBottom, fill);
				rects.fill(x, y + drop, right, y + drop + LINE, RAISED_LIGHT);
				if (!sunk) {
					rects.fill(x, faceBottom, right, bottom, RAISED_SIDE);
				}
				return sunk ? LINE : -LINE;
			}
			case BARE -> {
			}
		}
		return 0;
	}

	/** Corners cut two pixels, then one. */
	private static void rounded(RectSink rects, int x, int y, int right, int bottom, int fill) {
		rects.fill(x + 2, y, right - 2, y + 1, fill);
		rects.fill(x + 1, y + 1, right - 1, y + 2, fill);
		rects.fill(x, y + 2, right, bottom - 2, fill);
		rects.fill(x + 1, bottom - 2, right - 1, bottom - 1, fill);
		rects.fill(x + 2, bottom - 1, right - 2, bottom, fill);
	}

	/** A solid triangle centred on ({@code centerX}, {@code centerY}). */
	public static void arrow(RectSink rects, Direction direction, int centerX, int centerY, int color) {
		boolean tipFirst = direction == Direction.UP || direction == Direction.LEFT;
		boolean pointsAlongY = direction == Direction.UP || direction == Direction.DOWN;
		for (int step = 0; step < ARROW_ROWS; step++) {
			// The tip is one pixel; each step away from it is one pixel wider on both sides.
			int along = tipFirst ? step - ARROW_ROWS / 2 : ARROW_ROWS / 2 - 1 - step;
			if (pointsAlongY) {
				rects.fill(centerX - step, centerY + along, centerX + step + 1, centerY + along + 1, color);
			} else {
				rects.fill(centerX + along, centerY - step, centerX + along + 1, centerY + step + 1, color);
			}
		}
	}
}
