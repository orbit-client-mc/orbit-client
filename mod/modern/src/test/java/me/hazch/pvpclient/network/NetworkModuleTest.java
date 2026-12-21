package me.hazch.pvpclient.network;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class NetworkModuleTest {

	private static final NetworkModule MODULE = new NetworkModule();

	@Test
	void offersTheDiagnosticsKeyAndElementsWithThe189Ids() {
		assertThat(MODULE.features())
			.extracting(Feature::id, feature -> feature.keys().stream().map(FeatureKey::id).toList())
			.containsExactly(tuple("diagnosticsKey", List.of("toggle")));
		assertThat(MODULE.hudElements()).extracting(HudElement::id).containsExactly("diagnostics", "ping");
	}

	@Test
	void leavesOutTheReducedInterpolation() {
		assertThat(NetworkOptions.ALL).extracting(Option::path)
			.doesNotContain("network.reducedInterpolation", "network.diagInterpolation");
	}

	@Test
	void everySettingOfEveryElementIsADeclaredOptionAndShownOnce() {
		Set<Option<?>> declared = Set.copyOf(NetworkOptions.ALL);
		for (HudElement element : MODULE.hudElements()) {
			List<Setting> shown = new ArrayList<>(element.generalSettings());
			shown.addAll(element.settings());

			assertThat(declared).as(element.id()).containsAll(shown.stream().<Option<?>>map(Setting::option).toList());
			assertThat(declared).as(element.id()).containsAll(element.frame().options());
			assertThat(shown).as(element.id()).extracting(Setting::option).doesNotHaveDuplicates();
		}
	}

	@Test
	void noTwoOptionsShareAKey() {
		Set<String> paths = new HashSet<>();

		assertThat(NetworkOptions.ALL).allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
	}
}
