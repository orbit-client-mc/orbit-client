package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SamplerNamesTest {

	@Test
	void colortexNamesGiveTheirNumber() {
		assertThat(SamplerNames.colorBuffer("colortex0")).hasValue(0);
		assertThat(SamplerNames.colorBuffer("colortex7")).hasValue(7);
		assertThat(SamplerNames.colorBuffer("colortex12")).hasValue(12);
	}

	@Test
	void theOldNamesAreTheFirstEightBuffers() {
		assertThat(SamplerNames.colorBuffer("gcolor")).hasValue(0);
		assertThat(SamplerNames.colorBuffer("gdepth")).hasValue(1);
		assertThat(SamplerNames.colorBuffer("gnormal")).hasValue(2);
		assertThat(SamplerNames.colorBuffer("composite")).hasValue(3);
		assertThat(SamplerNames.colorBuffer("gaux1")).hasValue(4);
		assertThat(SamplerNames.colorBuffer("gaux4")).hasValue(7);
	}

	@Test
	void otherNamesAreNotColourBuffers() {
		assertThat(SamplerNames.colorBuffer("depthtex0")).isEmpty();
		assertThat(SamplerNames.colorBuffer("colortex")).isEmpty();
		assertThat(SamplerNames.colorBuffer("colortex123")).isEmpty();
		assertThat(SamplerNames.colorBuffer("mycolortex1")).isEmpty();
		assertThat(SamplerNames.colorBuffer("gaux5")).isEmpty();
	}

	@Test
	void theShadowMapsHaveTheirIndexes() {
		assertThat(SamplerNames.shadowDepthIndex("shadowtex0")).hasValue(0);
		assertThat(SamplerNames.shadowDepthIndex("shadow")).hasValue(0);
		assertThat(SamplerNames.shadowDepthIndex("watershadow")).hasValue(0);
		assertThat(SamplerNames.shadowDepthIndex("shadowtex1")).hasValue(1);
		assertThat(SamplerNames.shadowDepthIndex("shadowcolor0")).isEmpty();
		assertThat(SamplerNames.shadowColorIndex("shadowcolor0")).hasValue(0);
		assertThat(SamplerNames.shadowColorIndex("shadowcolor")).hasValue(0);
		assertThat(SamplerNames.shadowColorIndex("shadowcolor1")).hasValue(1);
		assertThat(SamplerNames.shadowColorIndex("shadowtex0")).isEmpty();
	}

	@Test
	void shadowMapSamplersAreRecognisedByName() {
		assertThat(SamplerNames.isShadowDepth("shadowtex0")).isTrue();
		assertThat(SamplerNames.isShadowDepth("shadowtex1")).isTrue();
		assertThat(SamplerNames.isShadowDepth("shadow")).isTrue();
		assertThat(SamplerNames.isShadowDepth("watershadow")).isTrue();
		assertThat(SamplerNames.isShadowDepth("shadowcolor0")).isFalse();
		assertThat(SamplerNames.isShadowDepth("depthtex0")).isFalse();
	}

	@Test
	void depthTexturesAreNumberedZeroToTwo() {
		assertThat(SamplerNames.depthTexture("depthtex0")).hasValue(0);
		assertThat(SamplerNames.depthTexture("depthtex1")).hasValue(1);
		assertThat(SamplerNames.depthTexture("depthtex2")).hasValue(2);
		assertThat(SamplerNames.depthTexture("gdepthtex")).hasValue(0);
		assertThat(SamplerNames.depthTexture("depthtex3")).isEmpty();
		assertThat(SamplerNames.depthTexture("colortex0")).isEmpty();
	}
}
