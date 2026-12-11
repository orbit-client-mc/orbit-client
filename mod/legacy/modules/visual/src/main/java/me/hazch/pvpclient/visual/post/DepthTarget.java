package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * A copy of the game's depth buffer as a texture the shaders can read. Vanilla keeps depth in a renderbuffer
 * (24 bits), which cannot be sampled, so it is blitted into this one. Same size and format as the source: a
 * depth blit between different formats is invalid.
 */
final class DepthTarget {

	/** {@code GL_DEPTH_COMPONENT24}, the format of vanilla's main depth renderbuffer. */
	private static final int DEPTH24 = 0x81A6;
	private static final int NO_COLOR = GL11.GL_NONE;

	final int width;
	final int height;
	final int texture;
	final int framebuffer;

	private DepthTarget(int width, int height, int texture, int framebuffer) {
		this.width = width;
		this.height = height;
		this.texture = texture;
		this.framebuffer = framebuffer;
	}

	/** Leaves the new texture and framebuffer bound; the caller restores the GL state. */
	static DepthTarget create(int width, int height) {
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		// Depth values are read as they are: no filtering, no comparison.
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, DEPTH24, width, height, 0, GL11.GL_DEPTH_COMPONENT,
			GL11.GL_UNSIGNED_INT, (ByteBuffer) null);

		int framebuffer = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
		// A framebuffer with no colour attachment is incomplete unless it says it draws and reads no colour.
		GL11.glDrawBuffer(NO_COLOR);
		GL11.glReadBuffer(NO_COLOR);
		int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
		if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
			GL30.glDeleteFramebuffers(framebuffer);
			GL11.glDeleteTextures(texture);
			throw new IllegalStateException("Depth framebuffer incomplete: 0x" + Integer.toHexString(status));
		}
		return new DepthTarget(width, height, texture, framebuffer);
	}

	/**
	 * Copies the depth of {@code source} into this target.
	 *
	 * @throws IllegalStateException when the driver reports an error (usually a depth format mismatch)
	 */
	void copyFrom(int source) {
		// An error left over from vanilla must not be taken for ours.
		while (GL11.glGetError() != GL11.GL_NO_ERROR) {
			// drain
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
		GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
		int error = GL11.glGetError();
		if (error != GL11.GL_NO_ERROR) {
			throw new IllegalStateException("Depth copy failed: GL error 0x" + Integer.toHexString(error));
		}
	}

	boolean hasSize(int width, int height) {
		return this.width == width && this.height == height;
	}

	void delete() {
		GL30.glDeleteFramebuffers(framebuffer);
		GL11.glDeleteTextures(texture);
	}
}
