package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import org.junit.jupiter.api.Test;

/** Which of a pack's geometry programs draws the terrain, with OptiFine's fallbacks. */
class TerrainProgramChoiceTest {

	private static final String BODY = "void main() {}\n";
	private static final ShaderProperties NO_PROPERTIES = properties("");

	private static ShaderProperties properties(String text) {
		return ShaderProperties.parse(text, Map.of(), Map.of());
	}

	private static ShaderPack packWith(String... programs) {
		String[] entries = new String[programs.length * 4];
		for (int i = 0; i < programs.length; i++) {
			entries[i * 4] = "shaders/" + programs[i] + ".vsh";
			entries[i * 4 + 1] = BODY;
			entries[i * 4 + 2] = "shaders/" + programs[i] + ".fsh";
			entries[i * 4 + 3] = BODY;
		}
		return ShaderPack.load(MemoryPack.of(entries));
	}

	@Test
	void opaqueTerrainUsesGbuffersTerrainWhenThePackHasIt() {
		ShaderPack pack = packWith("gbuffers_terrain", "gbuffers_basic", "final");
		assertThat(TerrainProgramChoice.programFor(pack, NO_PROPERTIES, false)).contains("gbuffers_terrain");
	}

	@Test
	void waterFallsBackToTheTerrainProgramWhenThePackHasNoWaterProgram() {
		ShaderPack pack = packWith("gbuffers_terrain", "final");
		assertThat(TerrainProgramChoice.programFor(pack, NO_PROPERTIES, true)).contains("gbuffers_terrain");
	}

	@Test
	void waterUsesItsOwnProgramWhenThereIsOne() {
		ShaderPack pack = packWith("gbuffers_terrain", "gbuffers_water", "final");
		assertThat(TerrainProgramChoice.programFor(pack, NO_PROPERTIES, true)).contains("gbuffers_water");
	}

	@Test
	void terrainFallsBackThroughTexturedLitTexturedAndBasic() {
		assertThat(TerrainProgramChoice.programFor(packWith("gbuffers_textured_lit", "gbuffers_basic", "final"), NO_PROPERTIES, false))
			.contains("gbuffers_textured_lit");
		assertThat(TerrainProgramChoice.programFor(packWith("gbuffers_textured", "gbuffers_basic", "final"), NO_PROPERTIES, false))
			.contains("gbuffers_textured");
		assertThat(TerrainProgramChoice.programFor(packWith("gbuffers_basic", "final"), NO_PROPERTIES, false)).contains("gbuffers_basic");
	}

	@Test
	void aProgramMissingItsVertexOrFragmentShaderDoesNotCount() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/gbuffers_terrain.fsh", BODY,
			"shaders/gbuffers_basic.vsh", BODY, "shaders/gbuffers_basic.fsh", BODY));
		assertThat(TerrainProgramChoice.programFor(pack, NO_PROPERTIES, false)).contains("gbuffers_basic");
	}

	@Test
	void aPackWithOnlyFullScreenProgramsHasNoTerrainProgram() {
		ShaderPack pack = packWith("composite", "final");
		assertThat(TerrainProgramChoice.providesTerrain(pack, NO_PROPERTIES)).isFalse();
		assertThat(TerrainProgramChoice.programFor(pack, NO_PROPERTIES, true)).isEmpty();
	}

	@Test
	void aPackWithOtherGeometryProgramsOnlyHasNoTerrainProgram() {
		ShaderPack pack = packWith("gbuffers_skybasic", "gbuffers_entities", "final");
		assertThat(TerrainProgramChoice.providesTerrain(pack, NO_PROPERTIES)).isFalse();
	}

	@Test
	void aProgramThePackSwitchedOffDoesNotDrawTheTerrain() {
		ShaderPack pack = packWith("gbuffers_terrain", "gbuffers_basic", "final");
		ShaderProperties off = properties("program.gbuffers_terrain.enabled=false\n");

		assertThat(TerrainProgramChoice.programFor(pack, off, false)).contains("gbuffers_basic");
	}
}
