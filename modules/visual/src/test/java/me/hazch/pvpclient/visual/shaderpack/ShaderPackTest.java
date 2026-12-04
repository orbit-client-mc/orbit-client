package me.hazch.pvpclient.visual.shaderpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import org.junit.jupiter.api.Test;

class ShaderPackTest {

	private static final String FINAL = String.join("\n",
		"#version 120",
		"#include \"lib/settings.glsl\"",
		"#define BLOOM // Glow around bright things",
		"#ifdef BLOOM",
		"#endif",
		"void main() {}",
		"");

	private static final String SETTINGS = String.join("\n",
		"#define QUALITY 2 // Overall quality [1 2 3]",
		"");

	private static MemoryPack pack() {
		return MemoryPack.of(
			"shaders/final.fsh", FINAL,
			"shaders/final.vsh", "void main() {}\n",
			"shaders/composite.fsh", "void main() {}\n",
			"shaders/gbuffers_terrain.vsh", "void main() {}\n",
			"shaders/lib/settings.glsl", SETTINGS,
			"shaders/shaders.properties", "screen=BLOOM QUALITY\n#ifdef BLOOM\nclouds=fancy\n#else\nclouds=off\n#endif\n");
	}

	@Test
	void listsProgramsThatHaveAVertexOrFragmentShader() {
		ShaderPack loaded = ShaderPack.load(pack());
		assertThat(loaded.programs()).containsExactly("composite", "final", "gbuffers_terrain");
	}

	@Test
	void findsOptionsInProgramsAndInTheirIncludes() {
		ShaderPack loaded = ShaderPack.load(pack());
		assertThat(loaded.options()).extracting(ShaderOption::name).containsExactlyInAnyOrder("BLOOM", "QUALITY");
		assertThat(loaded.problems()).isEmpty();
	}

	@Test
	void aProgramWithABrokenIncludeIsReportedButThePackStillLoads() {
		MemoryPack broken = MemoryPack.of(
			"shaders/final.fsh", "#include \"missing.glsl\"\n",
			"shaders/composite.fsh", "#define SSAO\n#ifdef SSAO\n#endif\n");
		ShaderPack loaded = ShaderPack.load(broken);
		assertThat(loaded.problems()).hasSize(1);
		assertThat(loaded.problems().get(0)).contains("shaders/missing.glsl");
		assertThat(loaded.options()).extracting(ShaderOption::name).containsExactly("SSAO");
	}

	@Test
	void aFolderWithoutProgramsIsNotAShaderPack() {
		assertThatThrownBy(() -> ShaderPack.load(MemoryPack.of("shaders/shaders.properties", "sun=false\n")))
			.isInstanceOf(PackException.class).hasMessageContaining("shader pack");
	}

	@Test
	void sourceExpandsIncludesAndAppliesTheChosenOptions() {
		ShaderPack loaded = ShaderPack.load(pack());
		String source = loaded.source("final.fsh", OptionValues.empty().with("QUALITY", "3").with("BLOOM", "false"));
		assertThat(source).contains("#define QUALITY 3 // Overall quality [1 2 3]");
		assertThat(source).contains("// #define BLOOM // Glow around bright things");
		assertThat(source).doesNotContain("#include");
	}

	@Test
	void propertiesSeeTheOptionChoices() {
		ShaderPack loaded = ShaderPack.load(pack());
		assertThat(loaded.properties(OptionValues.empty()).get("clouds")).contains("fancy");
		OptionValues noBloom = OptionValues.empty().with("BLOOM", "false");
		assertThat(loaded.properties(noBloom).get("clouds")).contains("off");
		assertThat(loaded.properties(noBloom).screen("")).hasSize(2);
	}

	@Test
	void aPackWithoutPropertiesHasEmptyOnes() {
		ShaderPack loaded = ShaderPack.load(MemoryPack.of("shaders/final.fsh", "void main() {}\n"));
		assertThat(loaded.properties(OptionValues.empty()).screen("")).isEmpty();
		assertThat(loaded.properties(OptionValues.empty()).get("clouds")).isEmpty();
	}

	@Test
	void aSwitchDefinedInAnIncludeAndTestedInTheProgramIsAnOption() {
		MemoryPack split = MemoryPack.of(
			"shaders/composite.fsh", "#include \"lib/settings.glsl\"\n#ifdef BLOOM\n#endif\n",
			"shaders/lib/settings.glsl", "#define BLOOM // Glow\n#define QUALITY 2 // [1 2 3]\n");
		ShaderPack loaded = ShaderPack.load(split);
		assertThat(loaded.options()).extracting(ShaderOption::name).containsExactlyInAnyOrder("BLOOM", "QUALITY");
		String off = loaded.source("composite.fsh", OptionValues.empty().with("BLOOM", "false"));
		assertThat(off).contains("// #define BLOOM // Glow").contains("#define QUALITY 2");
	}

	@Test
	void aSwitchDefinedInTheProgramAndTestedInAnIncludeIsAnOption() {
		MemoryPack split = MemoryPack.of(
			"shaders/composite.fsh", "#define SSAO\n#include \"lib/use.glsl\"\n",
			"shaders/lib/use.glsl", "#ifdef SSAO\n#endif\n");
		assertThat(ShaderPack.load(split).options()).extracting(ShaderOption::name).containsExactly("SSAO");
	}

	@Test
	void aSwitchTestedOnlyInAnotherProgramIsStillAnOption() {
		MemoryPack split = MemoryPack.of(
			"shaders/composite.fsh", "#define SSAO\n",
			"shaders/final.fsh", "#ifdef SSAO\n#endif\n");
		assertThat(ShaderPack.load(split).options()).extracting(ShaderOption::name).containsExactly("SSAO");
	}

	@Test
	void aDocumentedDefineDoesNotRewriteTheSourceWithoutTheUsersInput() {
		String text = "// To turn it off, comment out:\n// #define SSAO\n#define SSAO\n#ifdef SSAO\n#endif\n";
		ShaderPack loaded = ShaderPack.load(MemoryPack.of("shaders/final.fsh", text));
		assertThat(loaded.options()).hasSize(1);
		assertThat(loaded.options().get(0).conflicting()).isTrue();
		assertThat(loaded.source("final.fsh", OptionValues.empty())).isEqualTo(text);
		assertThat(loaded.source("final.fsh", OptionValues.empty().with("SSAO", "false"))).isEqualTo(text);
	}

	@Test
	void aFileThatIncludesItselfIsReportedAndThePackStillLoads() {
		MemoryPack loop = MemoryPack.of(
			"shaders/final.fsh", "#include \"a.glsl\"\n",
			"shaders/a.glsl", "#include \"b.glsl\"\n",
			"shaders/b.glsl", "#include \"a.glsl\"\n",
			"shaders/composite.fsh", "#define SSAO\n#ifdef SSAO\n#endif\n");
		ShaderPack loaded = ShaderPack.load(loop);
		assertThat(loaded.problems()).hasSize(1);
		assertThat(loaded.problems().get(0)).contains("includes itself");
		assertThat(loaded.options()).extracting(ShaderOption::name).containsExactly("SSAO");
	}

	@Test
	void filesOfListsWhichStagesAProgramHas() {
		ShaderPack loaded = ShaderPack.load(pack());
		assertThat(loaded.filesOf("final")).containsExactly("final.vsh", "final.fsh");
		assertThat(loaded.filesOf("composite")).containsExactly("composite.fsh");
		assertThat(loaded.filesOf("nothing")).isEmpty();
	}

	@Test
	void manyProgramsSharingAnIncludeTreeAreScannedOnce() {
		java.util.List<String> entries = new java.util.ArrayList<>();
		for (int i = 0; i < 40; i++) {
			entries.addAll(java.util.List.of("shaders/composite" + i + ".fsh", "#include \"lib/a.glsl\"\n"));
		}
		entries.addAll(java.util.List.of("shaders/lib/a.glsl", "#include \"b.glsl\"\n".repeat(50)));
		entries.addAll(java.util.List.of("shaders/lib/b.glsl", "#include \"c.glsl\"\n".repeat(50)));
		entries.addAll(java.util.List.of("shaders/lib/c.glsl", "float c;\n"));
		MemoryPack heavy = MemoryPack.of(entries.toArray(String[]::new));
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> {
			ShaderPack loaded = ShaderPack.load(heavy);
			assertThat(loaded.programs()).hasSize(40);
			assertThat(loaded.problems()).isEmpty();
		});
	}

	@Test
	void propertiesCanBeReadWithTheMacrosOfTheGlContext() {
		MemoryPack withGl = MemoryPack.of(
			"shaders/final.fsh", "void main() {}\n",
			"shaders/shaders.properties", "#if MC_GL_VERSION >= 330\nclouds=fancy\n#else\nclouds=off\n#endif\n");
		ShaderPack loaded = ShaderPack.load(withGl);
		assertThat(loaded.properties(OptionValues.empty(), java.util.Map.of("MC_GL_VERSION", "430")).get("clouds")).contains("fancy");
		assertThat(loaded.properties(OptionValues.empty()).get("clouds")).contains("off");
	}

	@Test
	void aPropertiesFileTheCheckerCannotEvaluateStillLoadsAndReportsWhy() {
		MemoryPack odd = MemoryPack.of(
			"shaders/final.fsh", "void main() {}\n",
			"shaders/shaders.properties", "#if SHADOW_DARKNESS > 0.5\nclouds=fancy\n#endif\nsun=false\n");
		ShaderProperties properties = ShaderPack.load(odd).properties(OptionValues.empty());
		assertThat(properties.flag("sun", true)).isFalse();
		assertThat(properties.problems()).isNotEmpty();
	}

	@Test
	void reportsTheNameOfItsSource() {
		assertThat(ShaderPack.load(pack()).name()).isEqualTo("memory");
	}
}
