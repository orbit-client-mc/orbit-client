package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.visual.shaderpack.pipeline.SamplerNames;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformKind;

/**
 * What the game's own draws and the pack's geometry programs agree on for textures: the texture of the thing being drawn is where
 * the game bound it (unit 0) and the lightmap is on unit 1; every other sampler of a program gets a stand-in texture of its kind.
 */
final class PackSamplers {

	/** Where the game binds the texture of what it draws. */
	static final int TEXTURE_UNIT = 0;
	/** Where the game binds the lightmap. */
	static final int LIGHTMAP_UNIT = 1;
	/** The first unit a program's other samplers can use: 2 belongs to the game's texture combiners, 3 and up are nobody's. */
	static final int FIRST_EXTRA_UNIT = 3;

	private PackSamplers() {
	}

	/** The sampler that reads the texture of what is being drawn: OptiFine and Iris accept all three names ({@code tex} is the old one). */
	static boolean isTexture(String name) {
		return name.equals("texture") || name.equals("gtexture") || name.equals("tex");
	}

	static boolean isLightmap(String name) {
		return name.equals("lightmap");
	}

	static boolean isTextureOrLightmap(String name) {
		return isTexture(name) || isLightmap(name);
	}

	/**
	 * Whether {@code depthtex<index>} is the depth without what is translucent: {@code depthtex0} has everything that was drawn,
	 * {@code depthtex1} only the opaque geometry and {@code depthtex2} the opaque geometry without the hand.
	 */
	static boolean readsOpaqueDepth(int depthTextureIndex) {
		return depthTextureIndex >= 1;
	}

	/**
	 * The geometry pass cannot read what it is drawing into, and has no shadow maps or pack textures yet: a black texture
	 * for a colour sampler, the far plane for a depth one and, for a shadow comparison, a depth that reads as lit.
	 * The one depth it can read is the opaque world's, kept before the translucent geometry starts ({@code opaqueDepth}, 0 when
	 * it has not been kept): that is not the texture being drawn into, so {@code depthtex1} and {@code depthtex2} get it.
	 */
	static int standIn(PackProgram.Uniform uniform, PackDummies dummies, int opaqueDepth) {
		if (uniform.kind() == UniformKind.SAMPLER_2D_SHADOW) {
			return dummies.litShadow;
		}
		if (SamplerNames.isNoise(uniform.name())) {
			return dummies.noise;
		}
		var depth = SamplerNames.depthTexture(uniform.name());
		if (depth.isPresent()) {
			return opaqueDepth != 0 && readsOpaqueDepth(depth.getAsInt()) ? opaqueDepth : dummies.farDepth;
		}
		if (SamplerNames.isShadowDepth(uniform.name())) {
			return dummies.farDepth;
		}
		return dummies.color;
	}
}
