package me.hazch.pvpclient.tab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.module.Setting;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class TabModuleTest {

	@Test
	void offersTheTabListOffByDefault() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new TabModule()));

		assertThat(registry.featuresOf(List.of("tab")))
			.extracting(entry -> entry.key(), entry -> entry.feature().category(),
				entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
			.containsExactly(Tuple.tuple("tab.tabList", FeatureCategory.HUD, false));
	}

	@Test
	void everySettingOfTheCardIsADeclaredOption() {
		Feature feature = new TabModule().features().get(0);

		assertThat(Set.copyOf(TabOptions.ALL))
			.containsAll(feature.settings().stream().<Option<?>>map(Setting::option).toList());
	}
}
