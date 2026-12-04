package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class SourceFinalizerTest {

	private static final Map<String, String> MACROS = new TreeMap<>(Map.of("MC_VERSION", "10809", "MC_OS_WINDOWS", ""));

	@Test
	void theMacrosGoRightAfterTheVersionLine() {
		SourceFinalizer.Finished finished = SourceFinalizer.finish("#version 120\nvoid main() {}\n", MACROS);
		assertThat(finished.source()).isEqualTo("#version 120\n#define MC_OS_WINDOWS\n#define MC_VERSION 10809\nvoid main() {}\n");
		assertThat(finished.addedLines()).isEqualTo(2);
	}

	@Test
	void withoutAVersionTheMacrosGoFirst() {
		assertThat(SourceFinalizer.finish("void main() {}\n", Map.of("MC_VERSION", "10809")).source())
			.isEqualTo("#define MC_VERSION 10809\nvoid main() {}\n");
	}

	@Test
	void aCommentBeforeTheVersionStaysBeforeIt() {
		String source = "// License\n#version 120\nfloat a;\n";
		assertThat(SourceFinalizer.finish(source, Map.of("A", "1")).source()).isEqualTo("// License\n#version 120\n#define A 1\nfloat a;\n");
	}

	@Test
	void aVersionInsideABlockCommentIsNotTheVersion() {
		String source = "/*\n#version 330\n*/\n#version 120\nfloat a;\n";
		String finished = SourceFinalizer.finish(source, Map.of("A", "1")).source();
		assertThat(finished).isEqualTo("/*\n#version 330\n*/\n#version 120\n#define A 1\nfloat a;\n");
	}

	@Test
	void aVersion120ShaderThatUsesTexelFetchIsMovedTo330Compatibility() {
		String source = "#version 120\nuniform sampler2D colortex6;\nvoid main() { float d = texelFetch(colortex6, ivec2(0), 0).r; }\n";
		String finished = SourceFinalizer.finish(source, Map.of("A", "1")).source();
		assertThat(finished).startsWith("#version 330 compatibility\n#define A 1\n");
		assertThat(finished).doesNotContain("#version 120");
	}

	@Test
	void aVersion120ShaderThatNeedsNothingNewKeepsItsVersion() {
		String source = "#version 120\nvarying vec2 uv;\nvoid main() { gl_FragData[0] = texture2D(tex, uv); }\n";
		assertThat(SourceFinalizer.finish(source, Map.of("A", "1")).source()).startsWith("#version 120\n#define A 1\n");
	}

	@Test
	void aShaderThatAlreadyDeclaresVersion130OrMoreIsNeverChanged() {
		String source = "#version 130\nvoid main() { float d = texelFetch(t, ivec2(0), 0).r; }\n";
		assertThat(SourceFinalizer.finish(source, Map.of()).source()).startsWith("#version 130\n");
		String core = "#version 150 core\nvoid main() { float d = texelFetch(t, ivec2(0), 0).r; }\n";
		assertThat(SourceFinalizer.finish(core, Map.of()).source()).startsWith("#version 150 core\n");
	}

	@Test
	void theLineCountIsTheSameWhenTheVersionIsMoved() {
		String source = "#version 120\nvoid main() { texelFetch(t, ivec2(0), 0); }\n";
		assertThat(SourceFinalizer.finish(source, MACROS).addedLines()).isEqualTo(2);
	}

	@Test
	void aSecondVersionLineFromAnIncludeIsBlankedAndTheLineCountKept() {
		String source = "#version 120\nfloat a;\n#version 120\nfloat b;\n";
		String finished = SourceFinalizer.finish(source, Map.of()).source();
		assertThat(finished).isEqualTo("#version 120\nfloat a;\n\nfloat b;\n");
	}

	@Test
	void anIndentedVersionLineCounts() {
		assertThat(SourceFinalizer.finish("  #  version 120\nx\n", Map.of("A", "1")).source())
			.isEqualTo("  #  version 120\n#define A 1\nx\n");
	}

	@Test
	void noMacrosLeavesTheSourceAlone() {
		String source = "#version 120\nvoid main() {}\n";
		SourceFinalizer.Finished finished = SourceFinalizer.finish(source, Map.of());
		assertThat(finished.source()).isEqualTo(source);
		assertThat(finished.addedLines()).isZero();
	}
}
