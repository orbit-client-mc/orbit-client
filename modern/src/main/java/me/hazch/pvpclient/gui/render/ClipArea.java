package me.hazch.pvpclient.gui.render;

/** A rectangle in GUI units, as the game clips, holding every screen pixel of the one asked for. */
record ClipArea(int x0, int y0, int x1, int y1) {

	/** From a rectangle in screen pixels; it grows outwards to whole GUI units, so nothing inside is cut. */
	static ClipArea of(int x, int y, int width, int height, int guiScale) {
		int left = Math.floorDiv(x, guiScale);
		int top = Math.floorDiv(y, guiScale);
		int right = width > 0 ? Math.ceilDiv(x + width, guiScale) : left;
		int bottom = height > 0 ? Math.ceilDiv(y + height, guiScale) : top;
		return new ClipArea(left, top, right, bottom);
	}
}
