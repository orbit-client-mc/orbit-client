package me.hazch.pvpclient.visual.shaderpack.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import org.junit.jupiter.api.Test;

class PackSettingsTest {

	private static final String PROGRAM = String.join("\n",
		"#define SSAO // Ambient occlusion",
		"#ifdef SSAO",
		"#endif",
		"#define QUALITY 2 // [1 2 3]",
		"#define BLOOM_AMOUNT 1 // [0 1 2]",
		"void main() {}",
		"");

	private static final String PROPERTIES = String.join("\n",
		"screen=<profile> QUALITY [EFFECTS]",
		"screen.EFFECTS=SSAO BLOOM_AMOUNT",
		"sliders=BLOOM_AMOUNT",
		"profile.LOW=QUALITY=1 SSAO=false",
		"profile.HIGH=QUALITY=3 SSAO=true",
		"");

	private static final String LANG = String.join("\n",
		"option.QUALITY=Quality",
		"screen.EFFECTS=Effects",
		"profile.LOW=Low",
		"profile.HIGH=High",
		"");

	private static PackSettings read(OptionValues saved) {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/final.vsh", "void main() {}\n",
			"shaders/final.fsh", PROGRAM,
			"shaders/shaders.properties", PROPERTIES,
			"shaders/lang/en_US.lang", LANG));
		return PackSettings.read("Memory.zip", pack, saved, Map.of(), "en_US");
	}

	@Test
	void readsTheOptionsTheLabelsAndTheMenuOfThePack() {
		PackSettings settings = read(OptionValues.empty());
		assertThat(settings.packName()).isEqualTo("Memory.zip");
		assertThat(settings.options()).extracting("name").containsExactly("SSAO", "QUALITY", "BLOOM_AMOUNT");
		assertThat(settings.lang().optionLabel("QUALITY")).isEqualTo("Quality");
		assertThat(SettingsLayout.cells("", settings.options(), settings.properties())).hasSize(3);
		assertThat(settings.properties().sliders()).containsExactly("BLOOM_AMOUNT");
	}

	@Test
	void startsFromWhatWasSaved() {
		PackSettings settings = read(OptionValues.empty().with("QUALITY", "3"));
		assertThat(settings.values().overrides()).containsEntry("QUALITY", "3");
	}

	@Test
	void changingValuesReturnsACopyAndKeepsTheOriginal() {
		PackSettings original = read(OptionValues.empty());
		PackSettings changed = original.withValues(OptionValues.empty().with("QUALITY", "1"));
		assertThat(original.values().overrides()).isEmpty();
		assertThat(changed.values().overrides()).containsEntry("QUALITY", "1");
	}

	@Test
	void knowsWhetherItDiffersFromAnotherState() {
		PackSettings original = read(OptionValues.empty());
		assertThat(original.differsFrom(original.withValues(OptionValues.empty().with("QUALITY", "1")))).isTrue();
		assertThat(original.differsFrom(original.withValues(OptionValues.empty().with("QUALITY", "2")))).isFalse();
	}

	@Test
	void theCurrentProfileIsTheOneTheValuesMatch() {
		PackSettings low = read(OptionValues.empty().with("QUALITY", "1").with("SSAO", "false"));
		assertThat(low.currentProfile()).contains("LOW");
		assertThat(low.profileLabel()).contains("Low");
		assertThat(read(OptionValues.empty().with("QUALITY", "1")).currentProfile()).isEmpty();
	}

	@Test
	void steppingTheProfileAppliesItsValuesAndWraps() {
		PackSettings start = read(OptionValues.empty().with("QUALITY", "1").with("SSAO", "false"));
		PackSettings high = start.stepProfile(1);
		assertThat(high.currentProfile()).contains("HIGH");
		assertThat(high.values().valueOf(high.options().get(1))).isEqualTo("3");
		assertThat(high.stepProfile(1).currentProfile()).contains("LOW");
		assertThat(start.stepProfile(-1).currentProfile()).contains("HIGH");
	}

	@Test
	void steppingFromNoProfileStartsAtTheFirstOrTheLast() {
		PackSettings custom = read(OptionValues.empty().with("QUALITY", "1"));
		assertThat(custom.stepProfile(1).currentProfile()).contains("LOW");
		assertThat(custom.stepProfile(-1).currentProfile()).contains("HIGH");
		assertThat(custom.profileLabel()).isEmpty();
	}

	@Test
	void aProfileThatContainsAnotherStillReadsAsItselfAndSteppingGoesOn() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/final.vsh", "void main() {}\n",
			"shaders/final.fsh", PROGRAM,
			"shaders/shaders.properties", String.join("\n",
				"profile.LOW=QUALITY=1",
				"profile.MEDIUM=profile.LOW BLOOM_AMOUNT=2",
				"profile.HIGH=QUALITY=3",
				"")));
		PackSettings start = PackSettings.read("Memory.zip", pack, OptionValues.empty().with("QUALITY", "1"), Map.of(), "en_US");
		assertThat(start.currentProfile()).contains("LOW");
		PackSettings medium = start.stepProfile(1);
		assertThat(medium.currentProfile()).contains("MEDIUM");
		PackSettings high = medium.stepProfile(1);
		assertThat(high.currentProfile()).contains("HIGH");
		assertThat(high.stepProfile(1).currentProfile()).contains("LOW");
		assertThat(medium.stepProfile(-1).currentProfile()).contains("LOW");
	}

	@Test
	void theAppliedProfileIsForgottenOnceTheValuesNoLongerMatchIt() {
		ShaderPack pack = ShaderPack.load(MemoryPack.of(
			"shaders/final.vsh", "void main() {}\n",
			"shaders/final.fsh", PROGRAM,
			"shaders/shaders.properties", String.join("\n",
				"profile.LOW=QUALITY=1",
				"profile.MEDIUM=profile.LOW BLOOM_AMOUNT=2",
				"")));
		PackSettings medium = PackSettings.read("Memory.zip", pack, OptionValues.empty().with("QUALITY", "1"), Map.of(), "en_US").stepProfile(1);
		PackSettings edited = medium.withValues(medium.values().with("BLOOM_AMOUNT", "0"));
		assertThat(edited.currentProfile()).contains("LOW");
	}

	@Test
	void choicesThatEqualThePacksDefaultsAreNotKept() {
		PackSettings settings = read(OptionValues.empty().with("QUALITY", "2").with("SSAO", "false"));
		assertThat(settings.values().overrides()).containsOnlyKeys("SSAO");
		PackSettings high = settings.stepProfile(-1);
		assertThat(high.currentProfile()).contains("HIGH");
		assertThat(high.values().overrides()).containsOnlyKeys("QUALITY");
	}

	@Test
	void anyOptionOfThePackCanBeFoundByName() {
		PackSettings settings = read(OptionValues.empty());
		assertThat(settings.option("QUALITY")).isPresent();
		assertThat(settings.option("NOPE")).isEmpty();
	}
}
