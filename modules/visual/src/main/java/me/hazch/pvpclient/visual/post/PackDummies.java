package me.hazch.pvpclient.visual.post;

import java.nio.ByteBuffer;
import me.hazch.pvpclient.visual.shaderpack.pipeline.NoiseImage;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * The pack's noise texture, and one-pixel textures for the samplers of a pack that this renderer has nothing for yet (shadow
 * maps...). A sampler left pointing at a texture of the wrong kind makes every draw fail, so each gets one of the right
 * kind: black for colour, and for depth the far plane, which a shadow comparison reads as "lit".
 */
final class PackDummies {

	/** Black and transparent, for colour samplers. */
	final int color;
	/** Opaque white: what a program of a stage reads when the game draws without a texture (vertex colours only). */
	final int white;
	/** Depth 1.0, read as it is. */
	final int farDepth;
	/** Depth 1.0 with the comparison on, for {@code sampler2DShadow}: always lit. */
	final int litShadow;
	/** Random bytes that wrap and interpolate: the pack's {@code noisetex}. */
	final int noise;

	private PackDummies(int color, int white, int farDepth, int litShadow, int noise) {
		this.color = color;
		this.white = white;
		this.farDepth = farDepth;
		this.litShadow = litShadow;
		this.noise = noise;
	}

	/**
	 * Leaves the last texture bound; the caller restores the GL state.
	 *
	 * @param noiseResolution the side of the noise picture, as the pack asked for it
	 */
	static PackDummies create(int noiseResolution) {
		int color = texture();
		// Direct buffers start zeroed: black and transparent.
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
			ByteBuffer.allocateDirect(4));
		int white = texture();
		ByteBuffer opaqueWhite = ByteBuffer.allocateDirect(4);
		for (int channel = 0; channel < 4; channel++) {
			opaqueWhite.put((byte) 0xFF);
		}
		opaqueWhite.flip();
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, opaqueWhite);
		int farDepth = depthTexture(false);
		int litShadow = depthTexture(true);
		return new PackDummies(color, white, farDepth, litShadow, noiseTexture(noiseResolution));
	}

	private static int noiseTexture(int requestedResolution) {
		int resolution = NoiseImage.clampResolution(requestedResolution);
		byte[] pixels = NoiseImage.bytes(resolution);
		ByteBuffer data = ByteBuffer.allocateDirect(pixels.length);
		data.put(pixels).flip();
		int texture = texture();
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, resolution, resolution, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
		return texture;
	}

	private static int texture() {
		int texture = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		return texture;
	}

	private static int depthTexture(boolean compare) {
		int texture = texture();
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, 1, 1, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT,
			new float[] {1.0F});
		if (compare) {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL30.GL_COMPARE_REF_TO_TEXTURE);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_FUNC, GL11.GL_LEQUAL);
		}
		return texture;
	}

	void delete() {
		GL11.glDeleteTextures(color);
		GL11.glDeleteTextures(white);
		GL11.glDeleteTextures(farDepth);
		GL11.glDeleteTextures(litShadow);
		GL11.glDeleteTextures(noise);
	}
}
