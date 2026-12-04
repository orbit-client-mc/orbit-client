package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import org.junit.jupiter.api.Test;

class IncludeExpanderTest {

	private static IncludeExpander expander(MemoryPack pack) {
		return new IncludeExpander(pack, text -> text);
	}

	@Test
	void textWithoutIncludesIsUnchanged() {
		MemoryPack pack = MemoryPack.of("shaders/final.fsh", "void main() {}\n");
		assertThat(expander(pack).expand("shaders/final.fsh")).isEqualTo("void main() {}\n");
	}

	@Test
	void relativeIncludeIsReplacedByTheFile() {
		MemoryPack pack = MemoryPack.of(
			"shaders/final.fsh", "#version 120\n#include \"lib/a.glsl\"\nvoid main() {}\n",
			"shaders/lib/a.glsl", "float a;\n");
		assertThat(expander(pack).expand("shaders/final.fsh"))
			.isEqualTo("#version 120\nfloat a;\nvoid main() {}\n");
	}

	@Test
	void absoluteIncludeStartsAtTheShadersFolder() {
		MemoryPack pack = MemoryPack.of(
			"shaders/lib/deep/b.glsl", "#include \"/common.inc\"\nfloat b;\n",
			"shaders/common.inc", "float common;\n");
		assertThat(expander(pack).expand("shaders/lib/deep/b.glsl")).isEqualTo("float common;\nfloat b;\n");
	}

	@Test
	void includesNestRelativeToTheirOwnFolder() {
		MemoryPack pack = MemoryPack.of(
			"shaders/main.fsh", "#include \"lib/a.glsl\"\n",
			"shaders/lib/a.glsl", "#include \"b.glsl\"\nfloat a;\n",
			"shaders/lib/b.glsl", "float b;\n");
		assertThat(expander(pack).expand("shaders/main.fsh")).isEqualTo("float b;\nfloat a;\n");
	}

	@Test
	void anIncludeInsideABlockCommentIsLeftAlone() {
		MemoryPack pack = MemoryPack.of("shaders/a.fsh", "/*\n#include \"missing.glsl\"\n*/\nfloat a;\n");
		assertThat(expander(pack).expand("shaders/a.fsh")).contains("#include \"missing.glsl\"");
	}

	@Test
	void theTransformIsAppliedToEveryFile() {
		MemoryPack pack = MemoryPack.of(
			"shaders/a.fsh", "#include \"b.inc\"\nRED\n",
			"shaders/b.inc", "RED\n");
		IncludeExpander expander = new IncludeExpander(pack, text -> text.replace("RED", "BLUE"));
		assertThat(expander.expand("shaders/a.fsh")).isEqualTo("BLUE\nBLUE\n");
	}

	@Test
	void aMissingFileNamesTheFileAndTheLine() {
		MemoryPack pack = MemoryPack.of("shaders/a.fsh", "float a;\n#include \"nope.glsl\"\n");
		assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
			.isInstanceOf(PackException.class)
			.hasMessageContaining("shaders/nope.glsl")
			.hasMessageContaining("shaders/a.fsh")
			.hasMessageContaining("line 2");
	}

	@Test
	void aMissingProgramIsReported() {
		assertThatThrownBy(() -> expander(MemoryPack.of()).expand("shaders/final.fsh"))
			.isInstanceOf(PackException.class).hasMessageContaining("shaders/final.fsh");
	}

	@Test
	void aMalformedIncludeIsReported() {
		MemoryPack pack = MemoryPack.of("shaders/a.fsh", "#include lib.glsl\n");
		assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
			.isInstanceOf(PackException.class).hasMessageContaining("line 1");
	}

	@Test
	void anIncludeThatLeavesThePackIsRefused() {
		MemoryPack pack = MemoryPack.of("shaders/a.fsh", "#include \"../../outside.inc\"\n");
		assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
			.isInstanceOf(PackException.class).hasMessageContaining("outside.inc");
	}

	@Test
	void anIncludeNamingAFileWindowsCouldNotHaveIsRefusedCleanly() {
		for (String name : new String[] {"x?.glsl", "a<b.glsl", "con.glsl", "trailing.", "tab\u0001.glsl"}) {
			MemoryPack pack = MemoryPack.of("shaders/a.fsh", "#include \"" + name + "\"\n");
			assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
				.as(name).isInstanceOf(PackException.class);
		}
	}

	@Test
	void aByteOrderMarkDoesNotHideTheFirstLine() {
		MemoryPack pack = MemoryPack.of(
			"shaders/a.fsh", "﻿#include \"b.glsl\"\nfloat a;\n",
			"shaders/b.glsl", "float b;\n");
		assertThat(expander(pack).expand("shaders/a.fsh")).isEqualTo("float b;\nfloat a;\n");
	}

	@Test
	void everyFileIsReadAndTransformedOnceNoMatterHowOftenItIsIncluded() {
		MemoryPack pack = MemoryPack.of(
			"shaders/a.fsh", "#include \"b.glsl\"\n#include \"b.glsl\"\n#include \"b.glsl\"\n",
			"shaders/b.glsl", "float b;\n");
		java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
		IncludeExpander expander = new IncludeExpander(pack, text -> {
			calls.incrementAndGet();
			return text;
		});
		assertThat(expander.expand("shaders/a.fsh")).isEqualTo("float b;\nfloat b;\nfloat b;\n");
		assertThat(calls).hasValue(2);
	}

	@Test
	void aTreeOfIncludesThatFansOutIsStoppedByTheIncludeBudget() {
		String hundredIncludes = "#include \"leaf.glsl\"\n".repeat(100);
		MemoryPack pack = MemoryPack.of(
			"shaders/a.fsh", "#include \"mid.glsl\"\n".repeat(100),
			"shaders/mid.glsl", hundredIncludes,
			"shaders/leaf.glsl", "float x;\n");
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () ->
			assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
				.isInstanceOf(PackException.class).hasMessageContaining("too many"));
	}

	@Test
	void textThatGrowsByRepeatedIncludesIsStoppedByTheOutputBudget() {
		String bigLine = "x".repeat(1_000_000) + "\n";
		MemoryPack pack = MemoryPack.of(
			"shaders/a.fsh", "#include \"big.glsl\"\n".repeat(IncludeExpander.MAX_OUTPUT_CHARS / 1_000_000 + 1),
			"shaders/big.glsl", bigLine);
		assertThatThrownBy(() -> expander(pack).expand("shaders/a.fsh"))
			.isInstanceOf(PackException.class).hasMessageContaining("too much text");
	}

	@Test
	void aFileThatIncludesItselfStopsAtTheDepthLimit() {
		MemoryPack pack = MemoryPack.of("shaders/loop.glsl", "#include \"loop.glsl\"\n");
		assertThatThrownBy(() -> expander(pack).expand("shaders/loop.glsl"))
			.isInstanceOf(PackException.class).hasMessageContaining("deeper than 10");
	}
}
