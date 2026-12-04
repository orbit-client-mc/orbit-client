package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The declarations are read from downloaded shaders: odd or hostile text must neither hang nor shift the outputs. */
class DrawBuffersHostileInputTest {

	private static final Map<String, String> NO_MACROS = Map.of();
	private static final Duration LIMIT = Duration.ofSeconds(5);

	private static DrawBuffers parse(String source) {
		return DrawBuffers.parse(source, NO_MACROS);
	}

	@Test
	void aLongRunOfSpacesAfterRenderTargetsStaysFast() {
		String source = "/* RENDERTARGETS:" + " ".repeat(30_000) + "x\nvoid main() {}\n";
		DrawBuffers result = assertTimeoutPreemptively(LIMIT, () -> parse(source));
		assertThat(result.declared()).isFalse();
	}

	@Test
	void aLongRunOfNewlinesAfterRenderTargetsStaysFast() {
		String source = "/* RENDERTARGETS:" + "\n".repeat(30_000) + "x\nvoid main() {}\n";
		assertTimeoutPreemptively(LIMIT, () -> parse(source));
	}

	@Test
	void aLongRunOfSpacesBeforeTheKeywordStaysFast() {
		String source = "/*" + " ".repeat(30_000) + "x DRAWBUFFERS:01 */\n";
		assertTimeoutPreemptively(LIMIT, () -> parse(source));
	}

	@Test
	void manyDeclarationsThatNeverCloseStayFast() {
		String source = "/* RENDERTARGETS: 1 2 3 \n".repeat(20_000);
		assertTimeoutPreemptively(LIMIT, () -> parse(source));
	}

	@Test
	void aHugeDigitStringIsNotAListOfBuffers() {
		DrawBuffers result = parse("/* DRAWBUFFERS:" + "1".repeat(100) + " */\n");
		assertThat(result.declared()).isFalse();
		assertThat(result.targets()).hasSize(DrawBuffers.MAX_TARGETS);
	}

	@Test
	void renderTargetsMaySpreadOverSpacesCommasAndLines() {
		DrawBuffers result = parse("/* RENDERTARGETS: 0, 2 ,\n 5 */\n");
		assertThat(result.targets()).containsExactly(0, 2, 5);
		assertThat(result.slots()).containsExactly(0, 2, 5);
		assertThat(result.declared()).isTrue();
	}

	@Test
	void anIgnoredEntryLeavesAGapSoLaterOutputsStayInPlace() {
		DrawBuffers result = parse("/* DRAWBUFFERS:091 */\n");
		assertThat(result.slots()).containsExactly(0, DrawBuffers.SKIPPED, 1);
		assertThat(result.targets()).containsExactly(0, 1);
		assertThat(result.unsupported()).containsExactly(9);
	}

	@Test
	void aBufferNamedTwiceIsSkippedTheSecondTime() {
		DrawBuffers result = parse("/* DRAWBUFFERS:001 */\n");
		assertThat(result.slots()).containsExactly(0, DrawBuffers.SKIPPED, 1);
		assertThat(result.targets()).containsExactly(0, 1);
	}

	@Test
	void withoutADeclarationEveryOutputGoesToItsOwnBuffer() {
		DrawBuffers result = parse("void main() {}\n");
		assertThat(result.slots()).containsExactly(0, 1, 2, 3, 4, 5, 6, 7);
		assertThat(result.declared()).isFalse();
	}
}
