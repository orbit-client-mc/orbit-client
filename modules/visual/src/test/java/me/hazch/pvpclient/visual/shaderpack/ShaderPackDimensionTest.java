package me.hazch.pvpclient.visual.shaderpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import org.junit.jupiter.api.Test;

/** Many packs keep their programs in {@code shaders/world0/} (overworld), {@code world-1} (nether) and {@code world1} (end). */
class ShaderPackDimensionTest {

	private static final String BODY = "void main() {}\n";

	@Test
	void aPackWithProgramsOnlyInTheOverworldFolderLoads() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/world0/final.vsh", BODY, "shaders/world0/final.fsh", "// overworld final\n"));
		assertThat(pack.programs()).containsExactly("final");
		assertThat(pack.filesOf("final")).containsExactly("final.vsh", "final.fsh");
		assertThat(pack.source("final.fsh", OptionValues.empty())).contains("overworld final");
	}

	@Test
	void theDimensionFolderReplacesTheProgramOfTheSameName() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/composite.vsh", BODY, "shaders/composite.fsh", "// root\n",
			"shaders/world0/composite.vsh", BODY, "shaders/world0/composite.fsh", "// world0\n"));
		assertThat(pack.source("composite.fsh", OptionValues.empty())).contains("world0").doesNotContain("root");
	}

	@Test
	void programsTheDimensionFolderLacksComeFromShaders() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/final.vsh", BODY, "shaders/final.fsh", "// root final\n",
			"shaders/world0/composite.vsh", BODY, "shaders/world0/composite.fsh", "// world0 composite\n"));
		assertThat(pack.programs()).containsExactlyInAnyOrder("final", "composite");
		assertThat(pack.source("final.fsh", OptionValues.empty())).contains("root final");
		assertThat(pack.source("composite.fsh", OptionValues.empty())).contains("world0 composite");
	}

	@Test
	void otherDimensionsAreNotReadForTheOverworld() {
		MemoryPack source = MemoryPack.of(
			"shaders/world0/final.vsh", BODY, "shaders/world0/final.fsh", BODY,
			"shaders/world-1/nether.vsh", BODY, "shaders/world-1/nether.fsh", BODY);
		assertThat(ShaderPack.load(source).programs()).containsExactly("final");
		assertThat(ShaderPack.load(source, "world-1").programs()).containsExactly("nether");
	}

	@Test
	void aStubInTheDimensionFolderCanIncludeFromTheShadersRootAndFromItsOwnLocation() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/world0/final.vsh", BODY,
			"shaders/world0/final.fsh", "#include \"/program/final.fsh\"\n#include \"../lib/common.glsl\"\n",
			"shaders/program/final.fsh", "// the real program\n",
			"shaders/lib/common.glsl", "// common\n"));
		String expanded = pack.source("final.fsh", OptionValues.empty());
		assertThat(expanded).contains("the real program").contains("common");
	}

	@Test
	void optionsDefinedBehindAStubAreFound() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/world0/final.vsh", BODY,
			"shaders/world0/final.fsh", "#include \"/program/final.fsh\"\n",
			"shaders/program/final.fsh", "#define BLOOM // Glow\n#ifdef BLOOM\n#endif\nvoid main() {}\n"));
		assertThat(pack.options()).extracting("name").contains("BLOOM");
	}

	@Test
	void aDimensionNameThatIsNotAFolderNameIsRefused() {
		MemoryPack source = MemoryPack.of("shaders/final.vsh", BODY, "shaders/final.fsh", BODY);
		assertThatThrownBy(() -> ShaderPack.load(source, "../x")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ShaderPack.load(source, "")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aPackWithNoProgramsAnywhereIsStillNotAShaderPack() {
		MemoryPack source = MemoryPack.of("shaders/world0/readme.txt", "hello\n");
		assertThatThrownBy(() -> ShaderPack.load(source)).isInstanceOf(PackException.class);
	}
}
