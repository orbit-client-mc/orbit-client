package me.hazch.pvpclient.hud.element;

import java.util.Arrays;

import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;

/**
 * Plain rectangles collected and drawn in one call, in the order they were added. Each one is what {@code GuiElement.fill} would
 * draw (same corners, same GL state, its colour per vertex instead of per call), so a batch of rectangles that nothing else is
 * drawn between looks the same as filling them one by one, at one draw instead of one per rectangle. Render thread only.
 */
final class RectBatch implements RectSink {

	private static final int FIELDS = 5;
	private static final int GL_QUADS = 7;
	private static final int BYTE = 0xFF;

	private int[] rects = new int[FIELDS * 32];
	private int count;

	/** Adds a rectangle; corners in any order, {@code color} as {@code 0xAARRGGBB}, like {@code GuiElement.fill}. */
	@Override
	public void fill(int x1, int y1, int x2, int y2, int color) {
		int offset = count * FIELDS;
		if (offset + FIELDS > rects.length) {
			rects = Arrays.copyOf(rects, rects.length * 2);
		}
		// GuiElement.fill orders the corners this way before drawing.
		rects[offset] = Math.max(x1, x2);
		rects[offset + 1] = Math.max(y1, y2);
		rects[offset + 2] = Math.min(x1, x2);
		rects[offset + 3] = Math.min(y1, y2);
		rects[offset + 4] = color;
		count++;
	}

	int size() {
		return count;
	}

	/** Draws what was added, then starts empty. */
	void flush() {
		if (count == 0) {
			return;
		}
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		GlStateManager.enableBlend();
		GlStateManager.disableTexture();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		buffer.begin(GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
		for (int i = 0; i < count; i++) {
			int offset = i * FIELDS;
			int left = rects[offset];
			int top = rects[offset + 1];
			int right = rects[offset + 2];
			int bottom = rects[offset + 3];
			int color = rects[offset + 4];
			int a = color >>> 24 & BYTE;
			int r = color >> 16 & BYTE;
			int g = color >> 8 & BYTE;
			int b = color & BYTE;
			buffer.vertex(left, bottom, 0.0).color(r, g, b, a).nextVertex();
			buffer.vertex(right, bottom, 0.0).color(r, g, b, a).nextVertex();
			buffer.vertex(right, top, 0.0).color(r, g, b, a).nextVertex();
			buffer.vertex(left, top, 0.0).color(r, g, b, a).nextVertex();
		}
		tesselator.end();
		// The vertex colours changed the GL colour behind GlStateManager's cache.
		GlStateManager.clearColor();
		GlStateManager.enableTexture();
		GlStateManager.disableBlend();
		count = 0;
	}
}
