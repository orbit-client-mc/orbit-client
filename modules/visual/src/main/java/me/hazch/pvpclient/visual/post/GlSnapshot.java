package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The GL state the post-processing passes change, read before and put back exactly afterwards. The passes use
 * raw GL calls only, never {@code GlStateManager}, so its cache stays true once this is restored. Where the game's own drawing runs
 * in the middle of a pass, {@link GameGlScope} keeps the cache true as well.
 */
final class GlSnapshot {

	private static final int[] CAPABILITIES = {
		GL11.GL_BLEND, GL11.GL_DEPTH_TEST, GL11.GL_ALPHA_TEST, GL11.GL_CULL_FACE, GL11.GL_SCISSOR_TEST
	};

	private final int program;
	private final int activeTexture;
	private final int[] textures;
	private final int drawFramebuffer;
	private final int readFramebuffer;
	private final int[] viewport = new int[4];
	private final boolean[] enabled = new boolean[CAPABILITIES.length];
	/** The colour write mask, red, green, blue, alpha: a clear and every draw honour it. */
	private final boolean[] colorMask = new boolean[4];
	/** What the depth buffer is written and tested with, the blend function and the clear values: a draw of the shadow map changes them. */
	private final boolean depthMask;
	private final int depthFunc;
	private final int[] blendFunc = new int[4];
	private final float[] clearColor = new float[4];
	private final double clearDepth;

	private GlSnapshot(int units) {
		textures = new int[units];
		program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		for (int unit = 0; unit < units; unit++) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
			textures[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		}
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		for (int i = 0; i < CAPABILITIES.length; i++) {
			enabled[i] = GL11.glIsEnabled(CAPABILITIES[i]);
		}
		ByteBuffer mask = ByteBuffer.allocateDirect(4);
		GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
		for (int i = 0; i < colorMask.length; i++) {
			colorMask[i] = mask.get(i) != 0;
		}
		depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
		blendFunc[0] = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
		blendFunc[1] = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
		blendFunc[2] = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
		blendFunc[3] = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
		GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
		clearDepth = GL11.glGetDouble(GL11.GL_DEPTH_CLEAR_VALUE);
	}

	/** Reads the state and leaves it as it is, for code that changes it and has to put it back ({@link GameGlScope}). */
	static GlSnapshot capture(int units) {
		return new GlSnapshot(Math.max(units, Quad.UNITS));
	}

	/** Reads the state and turns off everything that would change a full-screen pass. */
	static GlSnapshot takeForPasses() {
		return takeForPasses(Quad.UNITS);
	}

	/** As {@link #takeForPasses()}, for passes that read up to {@code units} textures (the 2D binding of each is saved). */
	static GlSnapshot takeForPasses(int units) {
		GlSnapshot snapshot = new GlSnapshot(Math.max(units, Quad.UNITS));
		for (int capability : CAPABILITIES) {
			GL11.glDisable(capability);
		}
		// Anaglyph (and other mods) can leave channels masked off; a pass must write all of them.
		GL11.glColorMask(true, true, true, true);
		return snapshot;
	}

	void restore() {
		GL11.glColorMask(colorMask[0], colorMask[1], colorMask[2], colorMask[3]);
		GL11.glDepthMask(depthMask);
		GL11.glDepthFunc(depthFunc);
		GL14.glBlendFuncSeparate(blendFunc[0], blendFunc[1], blendFunc[2], blendFunc[3]);
		GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
		GL11.glClearDepth(clearDepth);
		for (int i = 0; i < CAPABILITIES.length; i++) {
			if (enabled[i]) {
				GL11.glEnable(CAPABILITIES[i]);
			} else {
				GL11.glDisable(CAPABILITIES[i]);
			}
		}
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
		GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
		for (int unit = textures.length - 1; unit >= 0; unit--) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[unit]);
		}
		GL13.glActiveTexture(activeTexture);
		GL20.glUseProgram(program);
	}
}
