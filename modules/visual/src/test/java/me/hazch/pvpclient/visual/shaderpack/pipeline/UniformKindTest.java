package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfIVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfMat4;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec3;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec4;
import org.junit.jupiter.api.Test;

class UniformKindTest {

	@Test
	void typeCodesFromTheDriverMapToKinds() {
		assertThat(UniformKind.of(0x1406)).isEqualTo(UniformKind.FLOAT);
		assertThat(UniformKind.of(0x1404)).isEqualTo(UniformKind.INT);
		assertThat(UniformKind.of(0x8B50)).isEqualTo(UniformKind.VEC2);
		assertThat(UniformKind.of(0x8B51)).isEqualTo(UniformKind.VEC3);
		assertThat(UniformKind.of(0x8B52)).isEqualTo(UniformKind.VEC4);
		assertThat(UniformKind.of(0x8B53)).isEqualTo(UniformKind.IVEC2);
		assertThat(UniformKind.of(0x8B5C)).isEqualTo(UniformKind.MAT4);
		assertThat(UniformKind.of(0x8B5E)).isEqualTo(UniformKind.SAMPLER_2D);
		assertThat(UniformKind.of(0x8B62)).isEqualTo(UniformKind.SAMPLER_2D_SHADOW);
	}

	@Test
	void otherSamplersAreStillSamplers() {
		assertThat(UniformKind.of(0x8B60)).isEqualTo(UniformKind.SAMPLER_OTHER);
		assertThat(UniformKind.of(0x8B5F)).isEqualTo(UniformKind.SAMPLER_OTHER);
		assertThat(UniformKind.of(0x8DC1)).isEqualTo(UniformKind.SAMPLER_OTHER);
		assertThat(UniformKind.SAMPLER_OTHER.isSampler()).isTrue();
	}

	@Test
	void unknownTypesAreNotSet() {
		assertThat(UniformKind.of(0x8B5B)).isEqualTo(UniformKind.OTHER);
		assertThat(UniformKind.OTHER.isSampler()).isFalse();
		assertThat(UniformKind.of(0x1406).isSampler()).isFalse();
	}

	@Test
	void eachKindOnlyAcceptsItsOwnValue() {
		UniformValue floatValue = new OfFloat(1);
		UniformValue intValue = new OfInt(1);
		UniformValue vec2 = new OfVec2(1, 2);
		UniformValue vec3 = new OfVec3(1, 2, 3);
		UniformValue vec4 = new OfVec4(1, 2, 3, 4);
		UniformValue ivec2 = new OfIVec2(1, 2);
		UniformValue mat4 = new OfMat4(MatrixMath.identity());
		assertThat(UniformKind.FLOAT.accepts(floatValue)).isTrue();
		assertThat(UniformKind.INT.accepts(intValue)).isTrue();
		assertThat(UniformKind.VEC2.accepts(vec2)).isTrue();
		assertThat(UniformKind.VEC3.accepts(vec3)).isTrue();
		assertThat(UniformKind.VEC4.accepts(vec4)).isTrue();
		assertThat(UniformKind.IVEC2.accepts(ivec2)).isTrue();
		assertThat(UniformKind.MAT4.accepts(mat4)).isTrue();
		assertThat(UniformKind.INT.accepts(floatValue)).isFalse();
		assertThat(UniformKind.VEC3.accepts(vec4)).isFalse();
		assertThat(UniformKind.MAT4.accepts(vec4)).isFalse();
		assertThat(UniformKind.IVEC2.accepts(vec2)).isFalse();
	}

	@Test
	void anIntegerMayFillAFloatUniformButNotTheOtherWayRound() {
		assertThat(UniformKind.FLOAT.accepts(new OfInt(3))).isTrue();
		assertThat(UniformKind.INT.accepts(new OfFloat(3))).isFalse();
	}

	@Test
	void samplersAndUnknownTypesAcceptNoValue() {
		assertThat(UniformKind.SAMPLER_2D.accepts(new OfInt(0))).isFalse();
		assertThat(UniformKind.OTHER.accepts(new OfFloat(0))).isFalse();
	}
}
