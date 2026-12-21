package me.hazch.pvpclient.hud.element;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The rectangles of {@link KeyPainter} filled straight into the frame's GUI graphics; nothing is buffered, so there
 * is nothing to flush. One instance is reused frame after frame with {@link #target}, so drawing makes no garbage.
 * Render thread only.
 */
final class GuiRects implements RectSink {

	private GuiGraphicsExtractor graphics;

	/** Where the next rectangles go; call before every frame's drawing. */
	GuiRects target(GuiGraphicsExtractor graphics) {
		this.graphics = graphics;
		return this;
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int color) {
		graphics.fill(x1, y1, x2, y2, color);
	}
}
