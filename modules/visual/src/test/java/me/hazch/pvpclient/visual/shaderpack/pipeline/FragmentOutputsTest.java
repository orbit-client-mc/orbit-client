package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The outputs of a geometry shader that does not say which buffers it writes. */
class FragmentOutputsTest {

	@Test
	void findsTheHighestOutputTheCodeWrites() {
		assertThat(FragmentOutputs.highestWritten("void main(){ gl_FragData[0]=a; gl_FragData [ 2 ] = b; }")).isEqualTo(2);
	}

	@Test
	void anOutputMentionedInACommentIsNotWritten() {
		String code = "// gl_FragData[5] = old;\nvoid main(){ /* gl_FragData[6] = x; */ gl_FragData[1] = b; }";

		assertThat(FragmentOutputs.highestWritten(code)).isEqualTo(1);
	}

	@Test
	void anUnclosedBlockCommentHidesTheRestOfTheText() {
		assertThat(FragmentOutputs.highestWritten("gl_FragData[1] = a; /* gl_FragData[4] = b;")).isEqualTo(1);
	}

	@Test
	void aLayoutLocationOutputCounts() {
		String code = "layout(location = 0) out vec4 a;\nlayout (location=3) out vec4 b;\nvoid main(){ a = b = vec4(0.0); }";

		assertThat(FragmentOutputs.highestWritten(code)).isEqualTo(3);
	}

	@Test
	void aLayoutLocationOfAnInputDoesNotCount() {
		assertThat(FragmentOutputs.highestWritten("layout(location = 4) in vec4 a; void main(){}")).isZero();
	}

	@Test
	void aShaderThatOnlyWritesFragColorOrNothingHasTheFirstOutput() {
		assertThat(FragmentOutputs.highestWritten("void main(){ gl_FragColor = vec4(1.0); }")).isZero();
		assertThat(FragmentOutputs.highestWritten("")).isZero();
	}

	@Test
	void aGeometryShaderThatDoesNotDeclareItsOutputsGetsOnlyTheOnesItWrites() {
		DrawBuffers buffers = DrawBuffers.parseGeometry("void main(){ gl_FragData[0] = vec4(0.0); }", Map.of());

		assertThat(buffers.slots()).isEqualTo(List.of(0));
		assertThat(buffers.targets()).isEqualTo(List.of(0));
	}

	@Test
	void aDeclaredShaderKeepsItsDeclaration() {
		DrawBuffers buffers =
			DrawBuffers.parseGeometry("/* DRAWBUFFERS:56 */ void main(){ gl_FragData[0] = a; gl_FragData[1] = b; }", Map.of());

		assertThat(buffers.slots()).isEqualTo(List.of(5, 6));
	}

	@Test
	void anOutputBeyondTheLastBufferIsNotAskedFor() {
		DrawBuffers buffers = DrawBuffers.parseGeometry("void main(){ gl_FragData[12] = vec4(0.0); }", Map.of());

		assertThat(buffers.slots()).hasSize(DrawBuffers.MAX_TARGETS);
	}

	@Test
	void aHostileLongRunOfSpacesIsReadQuickly() {
		String hostile = "gl_FragData" + " ".repeat(200_000) + "x";

		long start = System.nanoTime();
		int highest = FragmentOutputs.highestWritten(hostile);

		assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(2_000L);
		assertThat(highest).isZero();
	}
}
