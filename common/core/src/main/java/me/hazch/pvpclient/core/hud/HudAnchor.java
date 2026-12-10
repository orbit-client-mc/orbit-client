package me.hazch.pvpclient.core.hud;

/**
 * The point of the screen a HUD element is attached to. Its offset is measured from that point, and the same
 * point of the element sits on it, so an element in a corner stays in that corner when the window is resized.
 */
public enum HudAnchor {
	TOP_LEFT(0, 0),
	TOP_CENTER(1, 0),
	TOP_RIGHT(2, 0),
	MIDDLE_LEFT(0, 1),
	CENTER(1, 1),
	MIDDLE_RIGHT(2, 1),
	BOTTOM_LEFT(0, 2),
	BOTTOM_CENTER(1, 2),
	BOTTOM_RIGHT(2, 2);

	private static final float HALF = 0.5F;
	private static final int THIRDS = 3;

	private final int column;
	private final int row;

	HudAnchor(int column, int row) {
		this.column = column;
		this.row = row;
	}

	/** 0 (left), 0.5 or 1 (right). */
	public float fractionX() {
		return column * HALF;
	}

	/** 0 (top), 0.5 or 1 (bottom). */
	public float fractionY() {
		return row * HALF;
	}

	public boolean isRight() {
		return column == 2;
	}

	/** The anchor of the third of the screen a point falls in. */
	public static HudAnchor nearest(float x, float y, float screenWidth, float screenHeight) {
		int column = third(x, screenWidth);
		int row = third(y, screenHeight);
		for (HudAnchor anchor : values()) {
			if (anchor.column == column && anchor.row == row) {
				return anchor;
			}
		}
		throw new IllegalStateException("No anchor for " + column + "," + row);
	}

	private static int third(float value, float size) {
		if (size <= 0) {
			return 0;
		}
		return Math.max(0, Math.min(THIRDS - 1, (int) (value / size * THIRDS)));
	}
}
