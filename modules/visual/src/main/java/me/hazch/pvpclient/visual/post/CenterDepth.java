package me.hazch.pvpclient.visual.post;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

/**
 * The depth at the centre of the screen, which a pack's depth of field focuses on ({@code centerDepthSmooth}). The pixel is read
 * into a pixel buffer and picked up a frame later, so the CPU never waits for the GPU to finish the world to get it; a frame's
 * lag disappears in the smoothing the pack asks for anyway. Render thread only.
 */
final class CenterDepth {

	/** What a pack sees before the first measurement: the middle of the depth range. */
	static final float UNMEASURED = 0.5F;

	private int buffer;
	private boolean pending;
	private float depth = UNMEASURED;

	/**
	 * Asks for the depth at the centre of what {@code framebuffer} holds (its depth attachment, {@code width} by {@code height}
	 * pixels), and gives what the previous frame's question found. Restores the bindings it changes.
	 */
	float measure(int framebuffer, int width, int height) {
		int readBinding = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int packBinding = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		try {
			if (buffer == 0) {
				buffer = GL15.glGenBuffers();
				GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffer);
				GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, Float.BYTES, GL15.GL_STREAM_READ);
			} else {
				GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffer);
			}
			if (pending) {
				float[] found = new float[1];
				GL15.glGetBufferSubData(GL21.GL_PIXEL_PACK_BUFFER, 0L, found);
				if (Float.isFinite(found[0])) {
					depth = Math.max(0.0F, Math.min(1.0F, found[0]));
				}
			}
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
			GL11.glReadPixels(width / 2, height / 2, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, 0L);
			pending = true;
		} finally {
			GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, packBinding);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);
		}
		return depth;
	}

	/** The last depth found, or {@link #UNMEASURED}. */
	float last() {
		return depth;
	}

	void delete() {
		if (buffer != 0) {
			GL15.glDeleteBuffers(buffer);
			buffer = 0;
		}
		pending = false;
	}
}
