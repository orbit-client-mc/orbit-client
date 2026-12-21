package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;

/**
 * Screen-space ambient occlusion: darkens creases and corners where the depth around a pixel rises above it.
 * Three passes: estimate the occlusion from the depth, smooth it (a 4x4 depth-aware blur that also cancels the
 * 4x4 noise pattern of the first pass), and multiply it into the image, leaving the hand alone.
 */
final class SsaoPass {

	private static final float TENTHS = 10.0F;

	private ShaderProgram occlusion;
	private ShaderProgram blur;
	private ShaderProgram apply;
	private PostTarget rawOcclusion;
	private PostTarget smoothOcclusion;

	void load(String vertex) {
		occlusion = ShaderProgram.load(vertex, "ssao.fsh");
		blur = ShaderProgram.load(vertex, "ssao_blur.fsh");
		apply = ShaderProgram.load(vertex, "ssao_apply.fsh");
	}

	/** Draws {@code source} with occlusion into {@code out}. */
	void run(PostTarget source, PostTarget out) {
		ensureTargets(source.width, source.height);
		float[] p = SceneDepth.projectionInfo();
		float texelX = 1.0F / source.width;
		float texelY = 1.0F / source.height;

		occlusion.use();
		occlusion.sampler("depth", 0);
		occlusion.uniform("proj", p[0], p[1], p[2], p[3]);
		occlusion.uniform("texel", texelX, texelY);
		occlusion.uniform("radius", ClientConfig.get(LegacyVisualOptions.SSAO_RADIUS) / TENTHS);
		occlusion.uniform("samples", ClientConfig.get(LegacyVisualOptions.SSAO_SAMPLES));
		Quad.draw(rawOcclusion, SceneDepth.worldTexture());

		blur.use();
		blur.sampler("occlusion", 0);
		blur.sampler("depth", 1);
		blur.uniform("proj", p[0], p[1], p[2], p[3]);
		blur.uniform("texel", texelX, texelY);
		Quad.draw(smoothOcclusion, rawOcclusion.texture, SceneDepth.worldTexture());

		apply.use();
		apply.sampler("source", 0);
		apply.sampler("occlusion", 1);
		apply.sampler("handDepth", 2);
		apply.uniform("intensity", PostMath.fraction(ClientConfig.get(LegacyVisualOptions.SSAO_INTENSITY)));
		apply.uniform("useHand", SceneDepth.hasHandMask() ? 1.0F : 0.0F);
		Quad.draw(out, source.texture, smoothOcclusion.texture, SceneDepth.handTexture());
	}

	void release() {
		if (rawOcclusion != null) {
			rawOcclusion.delete();
			smoothOcclusion.delete();
		}
		rawOcclusion = null;
		smoothOcclusion = null;
	}

	private void ensureTargets(int width, int height) {
		if (rawOcclusion != null && rawOcclusion.hasSize(width, height)) {
			return;
		}
		release();
		rawOcclusion = PostTarget.create(width, height);
		smoothOcclusion = PostTarget.create(width, height);
	}
}
