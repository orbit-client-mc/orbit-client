package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleFeature;
import org.junit.jupiter.api.Test;

class FeatureFilterTest {

	private static final List<Card> FEATURES = Card.of(List.of(
		new ModuleFeature("performance", Feature.toggle("entityCulling", "Culling de entidades",
			"No dibuja jugadores tapados.", FeatureCategory.PERFORMANCE, Option.bool("performance", "entityCulling", true))),
		new ModuleFeature("network", Feature.toggle("reducedInterpolation", "Interpolación adaptativa",
			"Rivales con menos retraso.", FeatureCategory.NETWORK, Option.bool("network", "reducedInterpolation", false))),
		new ModuleFeature("network", Feature.key("netOverlay", "Diagnóstico de red", "Ping real y jitter.",
			FeatureCategory.HUD, () -> "F8"))), List.of());

	@Test
	void emptyQueryAndNoCategoryShowsEverything() {
		assertThat(FeatureFilter.filter(FEATURES, null, "")).isEqualTo(FEATURES);
		assertThat(FeatureFilter.filter(FEATURES, null, "   ")).isEqualTo(FEATURES);
	}

	@Test
	void filtersByCategory() {
		assertThat(FeatureFilter.filter(FEATURES, FeatureCategory.HUD, ""))
			.extracting(Card::key).containsExactly("network.netOverlay");
	}

	@Test
	void searchIgnoresCaseAndAccents() {
		assertThat(FeatureFilter.filter(FEATURES, null, "INTERPOLACION"))
			.extracting(Card::key).containsExactly("network.reducedInterpolation");
		assertThat(FeatureFilter.filter(FEATURES, null, "diagnóstico"))
			.extracting(Card::key).containsExactly("network.netOverlay");
	}

	@Test
	void everyWordMustMatchNameOrDescription() {
		assertThat(FeatureFilter.filter(FEATURES, null, "jugadores culling"))
			.extracting(Card::key).containsExactly("performance.entityCulling");
		assertThat(FeatureFilter.filter(FEATURES, null, "culling ping")).isEmpty();
	}

	@Test
	void countsCardsPerCategoryInCategoryOrder() {
		assertThat(FeatureFilter.counts(FEATURES)).containsExactly(
			Map.entry(FeatureCategory.PERFORMANCE, 1),
			Map.entry(FeatureCategory.HUD, 1),
			Map.entry(FeatureCategory.NETWORK, 1));
	}
}
