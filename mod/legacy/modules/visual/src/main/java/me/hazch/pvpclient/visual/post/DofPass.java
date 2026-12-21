package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;

/**
 * Depth of field: what is away from the focus distance is blurred, more the further away it is. The focus
 * either follows what is under the crosshair (eased over time on the GPU, so nothing is read back) or stays at
 * a fixed distance. The hand is never blurred.
 */
final class DofPass {

	/** How quickly the focus catches up, per second, at a speed setting of 1. */
	private static final float RATE_PER_SPEED = 0.2F;
	private static final double NANOS_PER_SECOND = 1.0E9;

	private ShaderProgram focusShader;
	private ShaderProgram blur;
	private PostTarget focus;
	private PostTarget nextFocus;
	private boolean focusValid;

	void load(String vertex) {
		focusShader = ShaderProgram.load(vertex, "dof_focus.fsh");
		blur = ShaderProgram.load(vertex, "dof.fsh");
	}

	/** Draws {@code source} with depth of field into {@code out}; {@code frameNanos} paces the focus. */
	void run(PostTarget source, PostTarget out, long frameNanos) {
		ensureTargets();
		float[] p = SceneDepth.projectionInfo();
		boolean automatic = ClientConfig.get(LegacyVisualOptions.DOF_FOCUS) == FocusMode.AUTO;
		if (automatic) {
			updateFocus(p, frameNanos);
		}

		blur.use();
		blur.sampler("source", 0);
		blur.sampler("depth", 1);
		blur.sampler("handDepth", 2);
		blur.sampler("focus", 3);
		blur.uniform("proj", p[0], p[1], p[2], p[3]);
		blur.uniform("texel", 1.0F / source.width, 1.0F / source.height);
		blur.uniform("maxRadius", ClientConfig.get(LegacyVisualOptions.DOF_RADIUS));
		blur.uniform("strength", PostMath.fraction(ClientConfig.get(LegacyVisualOptions.DOF_STRENGTH)));
		blur.uniform("fixedFocus", automatic ? 0.0F : ClientConfig.get(LegacyVisualOptions.DOF_DISTANCE));
		blur.uniform("taps", ClientConfig.get(LegacyVisualOptions.DOF_SAMPLES));
		blur.uniform("useHand", SceneDepth.hasHandMask() ? 1.0F : 0.0F);
		Quad.draw(out, source.texture, SceneDepth.worldTexture(), SceneDepth.handTexture(), focus.texture);
	}

	private void updateFocus(float[] p, long frameNanos) {
		float rate = ClientConfig.get(LegacyVisualOptions.DOF_SPEED) * RATE_PER_SPEED;
		float blend = (float) (1.0 - Math.exp(-rate * Math.max(0L, frameNanos) / NANOS_PER_SECOND));
		focusShader.use();
		focusShader.sampler("depth", 0);
		focusShader.sampler("previous", 1);
		focusShader.uniform("proj", p[0], p[1], p[2], p[3]);
		focusShader.uniform("blend", blend);
		focusShader.uniform("snap", focusValid ? 0.0F : 1.0F);
		Quad.draw(nextFocus, SceneDepth.worldTexture(), focus.texture);
		PostTarget done = nextFocus;
		nextFocus = focus;
		focus = done;
		focusValid = true;
	}

	void release() {
		if (focus != null) {
			focus.delete();
			nextFocus.delete();
		}
		focus = null;
		nextFocus = null;
		focusValid = false;
	}

	private void ensureTargets() {
		if (focus == null) {
			focus = PostTarget.createFloat(1, 1);
			nextFocus = PostTarget.createFloat(1, 1);
			focusValid = false;
		}
	}
}
