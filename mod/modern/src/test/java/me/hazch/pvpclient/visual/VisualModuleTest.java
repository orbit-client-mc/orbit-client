package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class VisualModuleTest {

	private static final VisualModule MODULE = new VisualModule();

	@Test
	void offersTheSameCardsAs189ThatThisGameDoesNotAlreadyHave() {
		ModuleRegistry registry = new ModuleRegistry(List.of(MODULE));

		assertThat(registry.featuresOf(List.of("visual")))
				.extracting(entry -> entry.key())
				.containsExactly("visual.tooltipScroll", "visual.zoom", "visual.freelook", "visual.fog", "visual.outline",
						"visual.crosshair", "visual.distractions");
		assertThat(MODULE.features()).extracting(Feature::category).containsOnly(FeatureCategory.VISUAL);
	}

	@Test
	void showsLongTooltipsOnByDefaultAndLeavesTheRestOff() {
		List<Feature.Toggle> toggles = MODULE.features().stream()
				.filter(Feature.Toggle.class::isInstance).map(Feature.Toggle.class::cast).toList();

		assertThat(toggles).filteredOn(toggle -> toggle.option().defaultValue())
				.extracting(Feature::id).containsExactly("tooltipScroll");
	}

	@Test
	void freelookIsMarkedAsAnAdvantage() {
		assertThat(MODULE.features()).filteredOn(Feature::advantage).extracting(Feature::id).containsExactly("freelook");
	}

	@Test
	void zoomAndFreelookOfferTheirKeysWithThe189Ids() {
		assertThat(MODULE.features()).filteredOn(feature -> !feature.keys().isEmpty())
				.extracting(Feature::id, feature -> feature.keys().stream().map(FeatureKey::id).toList())
				.containsExactly(tuple("zoom", List.of("zoom")),
						tuple("freelook", List.of("freelook")));
	}

	@Test
	void everySettingIsADeclaredOptionShownOnce() {
		Set<Option<?>> declared = Set.copyOf(MODULE.options());
		List<Option<?>> shown = new ArrayList<>();
		for (Feature feature : MODULE.features()) {
			feature.settings().stream().map(Setting::option).forEach(shown::add);
			if (feature instanceof Feature.Toggle toggle) {
				shown.add(toggle.option());
			}
		}

		assertThat(declared).containsAll(shown);
		assertThat(shown).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(MODULE.options());
	}

	@Test
	void noTwoOptionsShareAKey() {
		Set<String> paths = new HashSet<>();

		assertThat(MODULE.options()).allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
	}

	@Test
	void distractionsLeaveOutWhatTheGameAlreadyOffers() {
		assertThat(MODULE.options()).extracting(Option::path)
				.doesNotContain("visual.hurtShake", "visual.hideVignette")
				.contains("visual.hideWaterOverlay", "visual.hidePortalOverlay", "visual.hidePumpkin", "visual.fireLevel");
	}
}
