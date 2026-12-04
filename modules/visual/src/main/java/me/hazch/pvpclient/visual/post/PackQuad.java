package me.hazch.pvpclient.visual.post;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/**
 * The full-screen quad of a pack's programs. Their vertex shaders are written for the fixed-function inputs the
 * game gives them: {@code ftransform()} on a vertex of a quad from (0,0) to (1,1) under an orthographic projection,
 * {@code gl_MultiTexCoord0} as the same corner, and a white {@code gl_Color}. Everything touched is put back:
 * the three matrices, the matrix mode and the current colour (which the game's own state cache assumes).
 */
final class PackQuad {

	private PackQuad() {
	}

	/** Draws into the framebuffer that is bound, over {@code width} by {@code height} pixels. */
	static void draw(int width, int height) {
		draw(new int[] {0, 0, width, height});
	}

	/** Draws over the rectangle {@code x, y, width, height} (pixels) of the framebuffer that is bound. */
	static void draw(int[] viewport) {
		int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
		float[] color = new float[4];
		GL11.glGetFloatv(GL11.GL_CURRENT_COLOR, color);
		// The texture matrix being replaced is that of unit 0.
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		pushIdentity(GL11.GL_PROJECTION);
		GL11.glOrtho(0.0, 1.0, 0.0, 1.0, -1.0, 1.0);
		pushIdentity(GL11.GL_MODELVIEW);
		pushIdentity(GL11.GL_TEXTURE);
		try {
			GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			GL11.glBegin(GL11.GL_QUADS);
			corner(0.0F, 0.0F);
			corner(1.0F, 0.0F);
			corner(1.0F, 1.0F);
			corner(0.0F, 1.0F);
			GL11.glEnd();
		} finally {
			pop(GL11.GL_TEXTURE);
			pop(GL11.GL_MODELVIEW);
			pop(GL11.GL_PROJECTION);
			GL11.glMatrixMode(matrixMode);
			GL11.glColor4f(color[0], color[1], color[2], color[3]);
		}
	}

	private static void corner(float x, float y) {
		GL11.glTexCoord2f(x, y);
		GL11.glVertex2f(x, y);
	}

	private static void pushIdentity(int mode) {
		GL11.glMatrixMode(mode);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
	}

	private static void pop(int mode) {
		GL11.glMatrixMode(mode);
		GL11.glPopMatrix();
	}
}
