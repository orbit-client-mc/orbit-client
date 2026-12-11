package me.hazch.pvpclient.gui.render;

import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;

/**
 * Draws the client's screens in real screen pixels (not the GUI scale): textured quads batched until the texture
 * changes, rounded rectangles from {@link CircleMask} textures, clipping with the scissor test. One frame is
 * {@link #begin} … {@link #end}; render thread only.
 */
public final class UiRenderer {

	private static final int GL_PROJECTION = 5889;
	private static final int GL_MODELVIEW = 5888;
	private static final float NEAR = 1000.0F;
	private static final float FAR = 3000.0F;
	private static final float DEPTH = -2000.0F;
	private static final float MIDDLE = 0.5F;

	private final Tesselator tesselator = Tesselator.getInstance();
	private BufferBuilder buffer;
	private boolean drawing;
	private int boundTexture = -1;
	private int frameHeight;
	private boolean clipping;

	public void begin(int width, int height) {
		frameHeight = height;
		GlStateManager.matrixMode(GL_PROJECTION);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.ortho(0, width, height, 0, NEAR, FAR);
		GlStateManager.matrixMode(GL_MODELVIEW);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.translatef(0.0F, 0.0F, DEPTH);
		GlStateManager.disableDepthTest();
		GlStateManager.disableAlphaTest();
		GlStateManager.disableLighting();
		GlStateManager.disableCull();
		GlStateManager.enableTexture();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		boundTexture = -1;
	}

	public void end() {
		flush();
		unclip();
		GlStateManager.disableBlend();
		GlStateManager.enableCull();
		GlStateManager.enableAlphaTest();
		GlStateManager.enableDepthTest();
		GlStateManager.matrixMode(GL_PROJECTION);
		GlStateManager.popMatrix();
		GlStateManager.matrixMode(GL_MODELVIEW);
		GlStateManager.popMatrix();
	}

	/** Only pixels inside the rectangle are drawn until {@link #unclip}. */
	public void clip(int x, int y, int width, int height) {
		flush();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(x, frameHeight - y - height, Math.max(0, width), Math.max(0, height));
		clipping = true;
	}

	public void unclip() {
		if (clipping) {
			flush();
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
			clipping = false;
		}
	}

	public void rect(float x, float y, float width, float height, int argb) {
		quad(Textures.solid(), x, y, x + width, y + height, MIDDLE, MIDDLE, MIDDLE, MIDDLE, argb);
	}

	public void roundRect(float x, float y, float width, float height, float radius, int argb) {
		int r = Math.round(Math.min(radius, Math.min(width, height) / 2.0F));
		if (r < 1) {
			rect(x, y, width, height, argb);
			return;
		}
		int texture = Textures.circle(r);
		float x1 = x + r;
		float x2 = x + width - r;
		float y1 = y + r;
		float y2 = y + height - r;
		float right = x + width;
		float bottom = y + height;
		quad(texture, x, y, x1, y1, 0, 0, MIDDLE, MIDDLE, argb);
		quad(texture, x2, y, right, y1, MIDDLE, 0, 1, MIDDLE, argb);
		quad(texture, x, y2, x1, bottom, 0, MIDDLE, MIDDLE, 1, argb);
		quad(texture, x2, y2, right, bottom, MIDDLE, MIDDLE, 1, 1, argb);
		quad(texture, x1, y, x2, y1, MIDDLE, 0, MIDDLE, MIDDLE, argb);
		quad(texture, x1, y2, x2, bottom, MIDDLE, MIDDLE, MIDDLE, 1, argb);
		quad(texture, x, y1, x1, y2, 0, MIDDLE, MIDDLE, MIDDLE, argb);
		quad(texture, x2, y1, right, y2, MIDDLE, MIDDLE, 1, MIDDLE, argb);
		quad(texture, x1, y1, x2, y2, MIDDLE, MIDDLE, MIDDLE, MIDDLE, argb);
	}

	/** A rounded rectangle with a {@code border}-pixel outline; both colours opaque. */
	public void roundRect(float x, float y, float width, float height, float radius, int border, int borderArgb, int fillArgb) {
		roundRect(x, y, width, height, radius, borderArgb);
		roundRect(x + border, y + border, width - 2 * border, height - 2 * border, Math.max(0, radius - border), fillArgb);
	}

	public void image(int texture, float x, float y, float width, float height, int argb) {
		quad(texture, x, y, x + width, y + height, 0, 0, 1, 1, argb);
	}

	public void quad(int texture, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int argb) {
		if (texture != boundTexture) {
			flush();
			GlStateManager.bindTexture(texture);
			boundTexture = texture;
		}
		if (!drawing) {
			buffer = tesselator.getBuffer();
			buffer.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			drawing = true;
		}
		int a = argb >>> 24;
		int r = argb >>> 16 & 0xFF;
		int g = argb >>> 8 & 0xFF;
		int b = argb & 0xFF;
		buffer.vertex(x0, y1, 0).texture(u0, v1).color(r, g, b, a).nextVertex();
		buffer.vertex(x1, y1, 0).texture(u1, v1).color(r, g, b, a).nextVertex();
		buffer.vertex(x1, y0, 0).texture(u1, v0).color(r, g, b, a).nextVertex();
		buffer.vertex(x0, y0, 0).texture(u0, v0).color(r, g, b, a).nextVertex();
	}

	private void flush() {
		if (drawing) {
			tesselator.end();
			drawing = false;
		}
	}
}
