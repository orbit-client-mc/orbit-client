package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DrawBuffersTest {

	private static DrawBuffers parse(String source) {
		return DrawBuffers.parse(source, Map.of());
	}

	@Test
	void withoutADeclarationTheFirstEightBuffersAreWritten() {
		DrawBuffers buffers = parse("void main() {}\n");
		assertThat(buffers).isEqualTo(DrawBuffers.DEFAULT);
		assertThat(buffers.targets()).containsExactly(0, 1, 2, 3, 4, 5, 6, 7);
		assertThat(buffers.declared()).isFalse();
	}

	@Test
	void drawBuffersListsTheDigitsInOrder() {
		DrawBuffers buffers = parse("/* DRAWBUFFERS:0257 */\nvoid main() {}\n");
		assertThat(buffers.targets()).containsExactly(0, 2, 5, 7);
		assertThat(buffers.declared()).isTrue();
	}

	@Test
	void theOrderIsTheOneWritten() {
		assertThat(parse("/* DRAWBUFFERS:210 */").targets()).containsExactly(2, 1, 0);
	}

	@Test
	void renderTargetsAreCommaSeparated() {
		assertThat(parse("/* RENDERTARGETS: 0,2,5,7 */").targets()).containsExactly(0, 2, 5, 7);
		assertThat(parse("/*RENDERTARGETS:1, 3*/").targets()).containsExactly(1, 3);
	}

	@Test
	void renderTargetsWinWhenBothArePresent() {
		assertThat(parse("/* DRAWBUFFERS:0 */\n/* RENDERTARGETS: 1 */").targets()).containsExactly(1);
	}

	@Test
	void buffersBeyondTheEightSupportedAreReportedAndIgnored() {
		DrawBuffers buffers = parse("/* RENDERTARGETS: 0,8,12,1 */");
		assertThat(buffers.targets()).containsExactly(0, 1);
		assertThat(buffers.unsupported()).containsExactly(8, 12);
	}

	@Test
	void aBufferNamedTwiceIsWrittenOnce() {
		DrawBuffers buffers = parse("/* DRAWBUFFERS:0110 */");
		assertThat(buffers.targets()).containsExactly(0, 1);
		assertThat(buffers.unsupported()).containsExactly(1, 0);
	}

	@Test
	void aDeclarationOnlyForUnsupportedBuffersLeavesNothingToWrite() {
		DrawBuffers buffers = parse("/* DRAWBUFFERS:9 */");
		assertThat(buffers.targets()).isEmpty();
		assertThat(buffers.declared()).isTrue();
	}

	@Test
	void theDeclarationOfTheBranchThatIsOffIsNotUsed() {
		String source = "#ifdef FANCY\n/* DRAWBUFFERS:012 */\n#else\n/* DRAWBUFFERS:0 */\n#endif\n";
		assertThat(DrawBuffers.parse(source, Map.of()).targets()).containsExactly(0);
		assertThat(DrawBuffers.parse(source, Map.of("FANCY", "")).targets()).containsExactly(0, 1, 2);
	}

	@Test
	void theShadersOwnDefinesDecideItsBranches() {
		String source = "#define FANCY\n#ifdef FANCY\n/* DRAWBUFFERS:01 */\n#else\n/* DRAWBUFFERS:0 */\n#endif\n";
		assertThat(parse(source).targets()).containsExactly(0, 1);
	}

	@Test
	void aSourceWithUnbalancedDirectivesIsStillRead() {
		assertThat(parse("#ifdef X\n/* DRAWBUFFERS:3 */\n").targets()).containsExactly(3);
	}

	@Test
	void aConditionTheCheckerCannotEvaluateCountsAsFalse() {
		String source = "#if SOMETHING > 0.5\n/* DRAWBUFFERS:012 */\n#else\n/* DRAWBUFFERS:0 */\n#endif\n";
		assertThat(parse(source).targets()).containsExactly(0);
	}
}
