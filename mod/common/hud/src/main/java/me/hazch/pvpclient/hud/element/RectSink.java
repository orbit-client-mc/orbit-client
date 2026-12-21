package me.hazch.pvpclient.hud.element;

/**
 * Where {@link KeyPainter} puts its rectangles; each client draws them its own way. Render thread only.
 */
@FunctionalInterface
public interface RectSink {

	/** A plain rectangle; corners in any order, {@code color} as {@code 0xAARRGGBB}. */
	void fill(int x1, int y1, int x2, int y2, int color);
}
