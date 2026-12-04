package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The textures a shader pack's shadow map is drawn into and read from: {@code shadowtex0} (depth of everything that casts a
 * shadow), {@code shadowtex1} (the same without what is translucent) and up to {@link #MAX_COLORS} {@code shadowcolor} buffers.
 *
 * A pack reads a shadow depth map either as a plain {@code sampler2D} (the depth itself) or as a {@code sampler2DShadow} (a
 * comparison, filtered by the hardware), and the same texture cannot be both, so each map has two copies: the depth the shadow pass
 * drew, and a copy of it set up for comparison. They are made together after the pass, a few blits of a small texture.
 */
final class PackShadowTargets {

	static final int MAX_COLORS = 2;
	private static final int COLOR_FORMAT = GL11.GL_RGBA8;

	final int resolution;
	private final int colorCount;
	private final DepthTarget depth0;
	private final DepthTarget depth0Compare;
	private final DepthTarget depth1;
	private final DepthTarget depth1Compare;
	private final int[] colors;
	private final int drawFramebuffer;
	private boolean ready;

	private PackShadowTargets(int resolution, DepthTarget depth0, DepthTarget depth0Compare, DepthTarget depth1, DepthTarget depth1Compare,
			int[] colors, int drawFramebuffer) {
		this.resolution = resolution;
		this.colorCount = colors.length;
		this.depth0 = depth0;
		this.depth0Compare = depth0Compare;
		this.depth1 = depth1;
		this.depth1Compare = depth1Compare;
		this.colors = colors;
		this.drawFramebuffer = drawFramebuffer;
	}

	/**
	 * Leaves some of the new objects bound: the caller restores the GL state (the textures of unit 0, the framebuffers).
	 *
	 * @param colorCount how many {@code shadowcolor} buffers the pack's shadow program writes, 0 to {@link #MAX_COLORS}
	 * @throws IllegalStateException when the driver cannot make them; nothing is left allocated then
	 */
	static PackShadowTargets create(int resolution, int colorCount) {
		if (colorCount < 0 || colorCount > MAX_COLORS) {
			throw new IllegalArgumentException("A shadow map has 0 to " + MAX_COLORS + " colour buffers, not " + colorCount);
		}
		DepthTarget[] depths = new DepthTarget[4];
		int[] colors = new int[colorCount];
		int framebuffer = 0;
		try {
			for (int i = 0; i < depths.length; i++) {
				depths[i] = DepthTarget.create(resolution, resolution);
			}
			setUpForComparison(depths[1].texture);
			setUpForComparison(depths[3].texture);
			for (int i = 0; i < colorCount; i++) {
				colors[i] = createColor(resolution);
			}
			framebuffer = createDrawFramebuffer(depths[0].texture, colors);
			return new PackShadowTargets(resolution, depths[0], depths[1], depths[2], depths[3], colors, framebuffer);
		} catch (RuntimeException | Error e) {
			for (DepthTarget depth : depths) {
				if (depth != null) {
					depth.delete();
				}
			}
			for (int color : colors) {
				if (color != 0) {
					GL11.glDeleteTextures(color);
				}
			}
			if (framebuffer != 0) {
				GL30.glDeleteFramebuffers(framebuffer);
			}
			throw e;
		}
	}

	/** The depth is compared with the third coordinate of the lookup, and the hardware filters the result. */
	private static void setUpForComparison(int texture) {
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL14.GL_COMPARE_R_TO_TEXTURE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_FUNC, GL11.GL_LEQUAL);
	}

	private static int createColor(int resolution) {
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, COLOR_FORMAT, resolution, resolution, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		return texture;
	}

	private static int createDrawFramebuffer(int depthTexture, int[] colors) {
		int framebuffer = GL30.glGenFramebuffers();
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTexture, 0);
		for (int i = 0; i < colors.length; i++) {
			GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0 + i, GL11.GL_TEXTURE_2D, colors[i], 0);
		}
		int[] drawBuffers = drawBuffersFor(colors.length);
		GL20.glDrawBuffers(drawBuffers);
		GL11.glReadBuffer(colors.length == 0 ? GL11.GL_NONE : GL30.GL_COLOR_ATTACHMENT0);
		int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
		if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
			GL30.glDeleteFramebuffers(framebuffer);
			throw new IllegalStateException("The shadow framebuffer is incomplete: 0x" + Integer.toHexString(status));
		}
		return framebuffer;
	}

	/** The draw buffers of a framebuffer with {@code colorCount} colour attachments; none at all when it has none. */
	static int[] drawBuffersFor(int colorCount) {
		if (colorCount == 0) {
			return new int[] {GL11.GL_NONE};
		}
		int[] buffers = new int[colorCount];
		for (int i = 0; i < colorCount; i++) {
			buffers[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
		}
		return buffers;
	}

	int colorCount() {
		return colorCount;
	}

	/**
	 * Binds the map's framebuffer, sets the viewport to the whole map and clears it: the depth to the far plane and the colour to
	 * white, which leaves a pack's tint alone where nothing was drawn. The caller has already turned off the tests that would stop a
	 * clear (scissor) and restores the state afterwards.
	 */
	void bindForDrawing() {
		ready = false;
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, drawFramebuffer);
		// The last program of the previous pass may have left only some of the buffers to be cleared.
		GL20.glDrawBuffers(drawBuffersFor(colorCount));
		GL11.glViewport(0, 0, resolution, resolution);
		GL11.glColorMask(true, true, true, true);
		GL11.glDepthMask(true);
		GL11.glClearColor(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glClearDepth(1.0);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
	}

	/**
	 * Points {@code gl_FragData} of the shadow program about to draw at the map's colour buffers: entry {@code i} goes to the buffer
	 * {@code slots[i]} names, or nowhere when it names none this map has. A program that writes no colour draws depth only.
	 */
	void useDrawBuffers(int[] slots) {
		if (slots.length == 0) {
			GL20.glDrawBuffers(new int[] {GL11.GL_NONE});
			return;
		}
		int[] buffers = new int[slots.length];
		for (int i = 0; i < slots.length; i++) {
			boolean exists = slots[i] != DrawBuffers.SKIPPED && slots[i] >= 0 && slots[i] < colorCount;
			buffers[i] = exists ? GL30.GL_COLOR_ATTACHMENT0 + slots[i] : GL11.GL_NONE;
		}
		GL20.glDrawBuffers(buffers);
	}

	/** The opaque shadow casters are drawn: their depth is kept as {@code shadowtex1}, before the translucent ones are added. */
	void keepOpaqueDepth() {
		depth1.copyFrom(drawFramebuffer);
	}

	/**
	 * The shadow pass is over: the comparison copies are made from the depth it drew, and from here on the textures can be read.
	 *
	 * @throws IllegalStateException when a copy fails
	 */
	void finishDrawing() {
		depth0Compare.copyFrom(drawFramebuffer);
		depth1Compare.copyFrom(depth1.framebuffer);
		ready = true;
	}

	/** The pass failed or is about to run again: the textures hold nothing that may be read. */
	void invalidate() {
		ready = false;
	}

	/** Whether a whole pass has drawn the textures, so that they may be read. */
	boolean isReady() {
		return ready;
	}

	/**
	 * @param index 0 for {@code shadowtex0}, 1 for {@code shadowtex1}
	 * @param compare true for the texture a {@code sampler2DShadow} reads, false for the depth itself
	 */
	int depthTexture(int index, boolean compare) {
		if (index == 0) {
			return compare ? depth0Compare.texture : depth0.texture;
		}
		return compare ? depth1Compare.texture : depth1.texture;
	}

	/** The texture of {@code shadowcolor<index>}, or 0 when the pack's shadow program does not write it. */
	int colorTexture(int index) {
		return index >= 0 && index < colors.length ? colors[index] : 0;
	}

	void delete() {
		ready = false;
		depth0.delete();
		depth0Compare.delete();
		depth1.delete();
		depth1Compare.delete();
		GL11.glDeleteTextures(colors);
		GL30.glDeleteFramebuffers(drawFramebuffer);
	}
}
