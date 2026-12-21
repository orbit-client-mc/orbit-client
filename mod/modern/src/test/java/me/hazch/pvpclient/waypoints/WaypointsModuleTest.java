package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.module.Setting;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class WaypointsModuleTest {

	@Test
	void offersWaypointsOnByDefaultWithThe189Ids() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new WaypointsModule()));

		assertThat(registry.featuresOf(List.of("waypoints")))
			.extracting(entry -> entry.key(), entry -> entry.feature().category(),
				entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
			.containsExactly(Tuple.tuple("waypoints.waypoints", FeatureCategory.HUD, true));
	}

	@Test
	void everySettingOfTheCardIsADeclaredOption() {
		Feature feature = new WaypointsModule().features().get(0);

		assertThat(Set.copyOf(WaypointOptions.ALL))
			.containsAll(feature.settings().stream().<Option<?>>map(Setting::option).toList());
	}

	@Test
	void theCardOffersTheThreeKeysOf189() {
		Feature feature = new WaypointsModule().features().get(0);

		assertThat(feature.keys()).extracting(FeatureKey::id).containsExactly("add", "list", "nextProfile");
	}
}
