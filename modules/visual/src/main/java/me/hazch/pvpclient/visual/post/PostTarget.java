package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** A colour texture (RGBA8 unless made with {@link #createFloat}) with its framebuffer, filtered linearly. */
final class PostTarget {

	final int width;
	final int height;
	final int texture;
	final int framebuffer;

	private PostTarget(int width, int height, int texture, int framebuffer) {
		this.width = width;
		this.height = height;
		this.texture = texture;
		this.framebuffer = framebuffer;
	}

	/** Leaves the new texture and framebuffer bound; the caller restores the GL state. */
	static PostTarget create(int width, int height) {
		return create(width, height, GL11.GL_RGBA8, GL11.GL_UNSIGNED_BYTE);
	}

	/** Half-float RGBA, for values that must not be clamped to 0..1 (a distance, for example). */
	static PostTarget createFloat(int width, int height) {
		return create(width, height, GL30.GL_RGBA16F, GL11.GL_FLOAT);
	}

	private static PostTarget create(int width, int height, int internalFormat, int type) {
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, GL11.GL_RGBA, type,
			(ByteBuffer) null);

		int framebuffer = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
		int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
		if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
			GL30.glDeleteFramebuffers(framebuffer);
			GL11.glDeleteTextures(texture);
			throw new IllegalStateException("Post-processing framebuffer incomplete: 0x" + Integer.toHexString(status));
		}
		return new PostTarget(width, height, texture, framebuffer);
	}

	boolean hasSize(int width, int height) {
		return this.width == width && this.height == height;
	}

	void delete() {
		GL30.glDeleteFramebuffers(framebuffer);
		GL11.glDeleteTextures(texture);
	}
}
