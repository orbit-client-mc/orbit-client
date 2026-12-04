package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PackSamplersTest {

	@Test
	void textureGtextureAndTexAreAllTheTextureOfWhatIsDrawn() {
		assertThat(PackSamplers.isTexture("texture")).isTrue();
		assertThat(PackSamplers.isTexture("gtexture")).isTrue();
		assertThat(PackSamplers.isTexture("tex")).isTrue();
	}

	@Test
	void otherSamplersAreNotTheTextureOfWhatIsDrawn() {
		assertThat(PackSamplers.isTexture("noisetex")).isFalse();
		assertThat(PackSamplers.isTexture("colortex0")).isFalse();
		assertThat(PackSamplers.isTexture("lightmap")).isFalse();
		assertThat(PackSamplers.isTexture("text")).isFalse();
	}

	@Test
	void depthtex1AndDepthtex2AreTheOpaqueDepthAndDepthtex0IsEverything() {
		assertThat(PackSamplers.readsOpaqueDepth(0)).isFalse();
		assertThat(PackSamplers.readsOpaqueDepth(1)).isTrue();
		assertThat(PackSamplers.readsOpaqueDepth(2)).isTrue();
	}

	@Test
	void theLightmapIsOnlyCalledLightmap() {
		assertThat(PackSamplers.isLightmap("lightmap")).isTrue();
		assertThat(PackSamplers.isLightmap("texture")).isFalse();
		assertThat(PackSamplers.isTextureOrLightmap("tex")).isTrue();
		assertThat(PackSamplers.isTextureOrLightmap("lightmap")).isTrue();
		assertThat(PackSamplers.isTextureOrLightmap("shadowtex0")).isFalse();
	}
}
