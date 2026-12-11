package me.hazch.pvpclient.visual.post;

import net.minecraft.client.render.pipeline.RenderTarget;
import org.lwjgl.opengl.GL11;

/**
 * The depth of the world, kept for the passes that need it (ambient occlusion, depth of field).
 *
 * <p>Vanilla draws the world, then clears the depth buffer to draw the hand, so by the time the effects run the
 * world's depth is gone. It is copied out just before that clear ({@link #captureWorld}). The hand's own depth,
 * which is what is left afterwards, is copied too ({@link #captureHand}) and marks the pixels the passes must
 * leave alone: the world depth under the hand is not the hand's. When the hand is not drawn the clear does not
 * happen, the depth at the end is the world's, and there is no mask.
 */
final class SceneDepth {

	/** Index of the perspective matrix entries the passes need: (0,0), (1,1), (2,2) and (3,2), column-major. */
	private static final int M00 = 0;
	private static final int M11 = 5;
	private static final int M22 = 10;
	private static final int M32 = 14;
	/** The matrix entry that is -1 for a perspective projection. */
	private static final int PERSPECTIVE = 11;

	private static DepthTarget world;
	private static DepthTarget hand;
	private static final float[] projection = new float[16];
	private static final float[] modelView = new float[16];
	private static boolean worldReady;
	private static boolean handMask;

	private SceneDepth() {
	}

	/**
	 * Call right before vanilla clears the depth for the hand.
	 *
	 * @param source the framebuffer the world was drawn into: the main one, or the shader pack's own
	 */
	static void captureWorld(RenderTarget main, int source, boolean handWillClear) {
		ensure(main.width, main.height);
		GL11.glGetFloatv(GL11.GL_PROJECTION_MATRIX, projection);
		if (projection[PERSPECTIVE] > -0.5F || projection[M11] == 0.0F) {
			return;
		}
		GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, modelView);
		world.copyFrom(source);
		worldReady = true;
		handMask = handWillClear;
	}

	/** Call when the effects run, with the main framebuffer holding what is left of the depth. */
	static void captureHand(RenderTarget main) {
		if (worldReady && handMask) {
			hand.copyFrom(main.frameBufferId);
		}
	}

	static boolean ready() {
		return worldReady;
	}

	/** Whether {@link #handTexture()} marks the hand (depth below 1) this frame. */
	static boolean hasHandMask() {
		return handMask;
	}

	static int worldTexture() {
		return world.texture;
	}

	static int handTexture() {
		return hand.texture;
	}

	/** (m00, m11, m22, m32) of the world projection, enough to turn a depth value into a distance. */
	static float[] projectionInfo() {
		return new float[] {projection[M00], projection[M11], projection[M22], projection[M32]};
	}

	/** The world's projection matrix as captured with the depth, column-major (a copy). */
	static float[] projectionMatrix() {
		return projection.clone();
	}

	/** The modelview matrix as it was when the depth was captured, column-major (a copy). */
	static float[] modelViewMatrix() {
		return modelView.clone();
	}

	/** The frame is over; next frame captures again. */
	static void endFrame() {
		worldReady = false;
		handMask = false;
	}

	static void release() {
		if (world != null) {
			world.delete();
		}
		if (hand != null) {
			hand.delete();
		}
		world = null;
		hand = null;
		endFrame();
	}

	private static void ensure(int width, int height) {
		if (world != null && world.hasSize(width, height)) {
			return;
		}
		release();
		world = DepthTarget.create(width, height);
		hand = DepthTarget.create(width, height);
	}
}
