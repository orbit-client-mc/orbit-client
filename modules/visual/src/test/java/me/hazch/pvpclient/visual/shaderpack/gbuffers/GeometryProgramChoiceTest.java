package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/** Which program draws each part of the world, with OptiFine's stand-ins. */
class GeometryProgramChoiceTest {

	private static Predicate<String> has(String... programs) {
		Set<String> present = Set.of(programs);
		return present::contains;
	}

	@Test
	void everyChainStartsWithItsOwnProgramAndEndsAtBasic() {
		for (GeometryStage stage : GeometryStage.values()) {
			assertThat(stage.programChain()).startsWith(stage.programName()).endsWith("gbuffers_basic");
		}
	}

	@Test
	void entitiesFallBackThroughTexturedLitAndTextured() {
		assertThat(GeometryStage.ENTITIES.programChain())
			.containsExactly("gbuffers_entities", "gbuffers_textured_lit", "gbuffers_textured", "gbuffers_basic");
	}

	@Test
	void sildursHasNoEntitiesOrHandProgramSoTheyUseTextured() {
		Predicate<String> sildurs = has("gbuffers_textured", "gbuffers_basic", "gbuffers_terrain", "gbuffers_water", "gbuffers_block");

		assertThat(GeometryProgramChoice.programFor(GeometryStage.ENTITIES, sildurs)).contains("gbuffers_textured");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.HAND, sildurs)).contains("gbuffers_textured");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.TEXTURED_LIT, sildurs)).contains("gbuffers_textured");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.WEATHER, sildurs)).contains("gbuffers_textured");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.BLOCK, sildurs)).contains("gbuffers_block");
	}

	@Test
	void aProgramOfThePackTakesOverFromItsStandIn() {
		Predicate<String> pack = has("gbuffers_entities", "gbuffers_textured", "gbuffers_basic");

		assertThat(GeometryProgramChoice.programFor(GeometryStage.ENTITIES, pack)).contains("gbuffers_entities");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.ENTITIES_GLOWING, pack)).contains("gbuffers_entities");
		assertThat(GeometryProgramChoice.programFor(GeometryStage.HAND, pack)).contains("gbuffers_textured");
	}

	@Test
	void aPackWithNoGeometryProgramsDrawsNothingItself() {
		assertThat(GeometryProgramChoice.programFor(GeometryStage.ENTITIES, has("composite", "final"))).isEmpty();
		assertThat(GeometryProgramChoice.reachablePrograms(has("composite", "final"))).isEmpty();
	}

	@Test
	void theReachableProgramsAreTheOnesSomeStageWouldUse() {
		Predicate<String> sildurs =
			has("gbuffers_textured", "gbuffers_basic", "gbuffers_terrain", "gbuffers_clouds", "gbuffers_skybasic", "composite");

		assertThat(GeometryProgramChoice.reachablePrograms(sildurs))
			.containsExactlyInAnyOrder("gbuffers_textured", "gbuffers_basic", "gbuffers_terrain", "gbuffers_clouds", "gbuffers_skybasic");
	}

	@Test
	void terrainKeepsTheProgramsItAlwaysHad() {
		assertThat(GeometryStage.TERRAIN.programChain())
			.containsExactly("gbuffers_terrain", "gbuffers_textured_lit", "gbuffers_textured", "gbuffers_basic");
		assertThat(GeometryStage.WATER.programChain())
			.containsExactly("gbuffers_water", "gbuffers_terrain", "gbuffers_textured_lit", "gbuffers_textured", "gbuffers_basic");
	}
}
