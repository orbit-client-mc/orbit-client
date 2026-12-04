package me.hazch.pvpclient.visual.post;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** One full-screen pass with the program already in use; the textures go on units 0, 1, 2... in order. */
final class Quad {

	/** Texture units a pass may read; {@link GlSnapshot} saves and restores exactly these. */
	static final int UNITS = 4;

	private Quad() {
	}

	static void draw(PostTarget out, int... textures) {
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, out.framebuffer);
		GL11.glViewport(0, 0, out.width, out.height);
		// Highest unit first, so the active unit ends on 0.
		for (int unit = Math.min(textures.length, UNITS) - 1; unit >= 0; unit--) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[unit]);
		}
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		GL11.glBegin(GL11.GL_QUADS);
		GL11.glVertex2f(-1.0F, -1.0F);
		GL11.glVertex2f(1.0F, -1.0F);
		GL11.glVertex2f(1.0F, 1.0F);
		GL11.glVertex2f(-1.0F, 1.0F);
		GL11.glEnd();
	}
}
