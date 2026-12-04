package me.hazch.pvpclient.visual.shaderpack.blocks;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Reading a pack's {@code block.properties}: which ids it gives to which blocks. */
class BlockPropertiesTest {

	private static final Map<String, String> MC_1_8_9 = Map.of("MC_VERSION", "10809");

	private static BlockProperties parse(String text) {
		return BlockProperties.parse(text, MC_1_8_9);
	}

	@Test
	void readsTheBlocksOfEachId() {
		BlockProperties properties = parse("block.10031 = grass fern\nblock.10018 = leaves\n");

		assertThat(properties.ids()).containsExactly(10031, 10018);
		assertThat(properties.selectorsOf(10031)).extracting(BlockSelector::name).containsExactly("grass", "fern");
		assertThat(properties.selectorsOf(10031)).extracting(BlockSelector::namespace).containsOnly("minecraft");
		assertThat(properties.problems()).isEmpty();
	}

	@Test
	void takesTheBranchThatAppliesToMinecraft189() {
		BlockProperties properties = parse("""
			#if MC_VERSION >= 11300
			block.10031 = grass fern
			#else
			block.10031 = tallgrass
			#endif
			""");

		assertThat(properties.selectorsOf(10031)).extracting(BlockSelector::name).containsExactly("tallgrass");
	}

	@Test
	void readsANamespaceBeforeTheName() {
		BlockProperties properties = parse("block.32 = minecraft:red_flower ic2:nether_flower\n");

		assertThat(properties.selectorsOf(32)).extracting(BlockSelector::namespace).containsExactly("minecraft", "ic2");
		assertThat(properties.selectorsOf(32)).extracting(BlockSelector::name).containsExactly("red_flower", "nether_flower");
	}

	@Test
	void readsPropertiesWithOrWithoutANamespace() {
		BlockProperties properties = parse("block.10175 = double_plant:half=lower minecraft:red_flower:type=white_tulip\n");

		BlockSelector plant = properties.selectorsOf(10175).get(0);
		assertThat(plant.namespace()).isEqualTo("minecraft");
		assertThat(plant.name()).isEqualTo("double_plant");
		assertThat(plant.properties()).isEqualTo(Map.of("half", Set.of("lower")));
		BlockSelector flower = properties.selectorsOf(10175).get(1);
		assertThat(flower.name()).isEqualTo("red_flower");
		assertThat(flower.properties()).isEqualTo(Map.of("type", Set.of("white_tulip")));
	}

	@Test
	void readsSeveralPropertiesAndSeveralValues() {
		BlockProperties properties = parse("block.40 = stairs:facing=north,south:half=top\n");

		assertThat(properties.selectorsOf(40).get(0).properties())
			.isEqualTo(Map.of("facing", Set.of("north", "south"), "half", Set.of("top")));
	}

	@Test
	void readsTheBlockNumberAndMetadataOfTheOldFormat() {
		BlockProperties properties = parse("block.34 = 38:6 38:7 83\n");

		List<BlockSelector> selectors = properties.selectorsOf(34);
		assertThat(selectors).extracting(BlockSelector::legacyId).containsExactly(38, 38, 83);
		assertThat(selectors).extracting(BlockSelector::meta).containsExactly(6, 7, BlockSelector.ANY);
		assertThat(selectors).extracting(BlockSelector::name).containsOnlyNulls();
	}

	@Test
	void aTrailingBackslashContinuesTheLine() {
		BlockProperties properties = parse("block.10059 = wheat \\\n   carrots \\\n   potatoes\n");

		assertThat(properties.selectorsOf(10059)).extracting(BlockSelector::name).containsExactly("wheat", "carrots", "potatoes");
	}

	@Test
	void ignoresCommentsBlankLinesAndOtherKeys() {
		BlockProperties properties = parse("# block.1 = stone\n\nlayer.translucent = water\nblock.2 = dirt\n");

		assertThat(properties.ids()).containsExactly(2);
		assertThat(properties.problems()).isEmpty();
	}

	@Test
	void namesInUpperCaseAreTheSameBlocks() {
		BlockProperties properties = parse("block.7 = Glowstone\n");

		assertThat(properties.selectorsOf(7).get(0).name()).isEqualTo("glowstone");
	}

	@Test
	void aTokenThatIsNotABlockIsSkippedAndNoted() {
		BlockProperties properties = parse("block.5 = stone ../../etc stone:=x dirt\n");

		assertThat(properties.selectorsOf(5)).extracting(BlockSelector::name).containsExactly("stone", "dirt");
		assertThat(properties.problems()).hasSize(2);
	}

	@Test
	void anIdOutOfRangeIsSkippedAndNoted() {
		BlockProperties properties = parse("block.99999999 = stone\nblock.70000 = dirt\nblock.8 = sand\n");

		assertThat(properties.ids()).containsExactly(8);
		assertThat(properties.problems()).hasSize(2);
	}

	@Test
	void aSecondLineForTheSameIdReplacesTheFirstAndIsNoted() {
		BlockProperties properties = parse("block.9 = stone\nblock.9 = dirt\n");

		assertThat(properties.selectorsOf(9)).extracting(BlockSelector::name).containsExactly("dirt");
		assertThat(properties.problems()).hasSize(1);
	}

	@Test
	void unbalancedDirectivesGiveNoBlocksAndANoteInsteadOfAnError() {
		BlockProperties properties = parse("#if MC_VERSION >= 11300\nblock.1 = stone\n");

		assertThat(properties.ids()).isEmpty();
		assertThat(properties.problems()).isNotEmpty();
	}

	@Test
	void anIdWithNoBlocksIsKeptAsEmpty() {
		BlockProperties properties = parse("block.12 =\n");

		assertThat(properties.ids()).isEmpty();
	}

	@Test
	void aHostileFileCannotMakeMoreSelectorsThanTheLimit() {
		StringBuilder text = new StringBuilder("block.1 =");
		for (int i = 0; i < BlockProperties.MAX_SELECTORS + 500; i++) {
			text.append(" b").append(i);
		}
		BlockProperties properties = parse(text.toString());

		assertThat(properties.selectorsOf(1)).hasSize(BlockProperties.MAX_SELECTORS);
		assertThat(properties.problems()).isNotEmpty();
	}

	@Test
	void aSelectorMatchesABlockOfItsNameWithTheValuesItAsksFor() {
		BlockSelector selector = parse("block.1 = double_plant:half=lower\n").selectorsOf(1).get(0);

		assertThat(selector.matchesName("minecraft", "double_plant")).isTrue();
		assertThat(selector.matchesName("minecraft", "tallgrass")).isFalse();
		assertThat(selector.matchesName("other", "double_plant")).isFalse();
		assertThat(selector.matchesValues(Map.of("half", "lower", "variant", "sunflower"))).isTrue();
		assertThat(selector.matchesValues(Map.of("half", "upper"))).isFalse();
		assertThat(selector.matchesValues(Map.of("variant", "sunflower"))).isFalse();
	}

	@Test
	void aSelectorWithNoPropertiesMatchesEveryStateOfTheBlock() {
		BlockSelector selector = parse("block.1 = stone\n").selectorsOf(1).get(0);

		assertThat(selector.matchesValues(Map.of())).isTrue();
		assertThat(selector.matchesValues(Map.of("variant", "granite"))).isTrue();
	}

	@Test
	void aSelectorOfTheOldFormatMatchesTheNumberAndOptionallyTheMetadata() {
		BlockSelector withMeta = parse("block.1 = 38:6\n").selectorsOf(1).get(0);
		BlockSelector withoutMeta = parse("block.1 = 83\n").selectorsOf(1).get(0);

		assertThat(withMeta.matchesLegacy(38, 6)).isTrue();
		assertThat(withMeta.matchesLegacy(38, 5)).isFalse();
		assertThat(withMeta.matchesLegacy(39, 6)).isFalse();
		assertThat(withoutMeta.matchesLegacy(83, 0)).isTrue();
		assertThat(withoutMeta.matchesLegacy(83, 15)).isTrue();
		assertThat(withMeta.matchesName("minecraft", "red_flower")).isFalse();
	}
}
