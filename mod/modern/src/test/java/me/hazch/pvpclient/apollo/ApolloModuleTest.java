package me.hazch.pvpclient.apollo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class ApolloModuleTest {

	@Test
	void offersTheOverallSwitchOnByDefault() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new ApolloModule()));

		assertThat(registry.featuresOf(List.of("apollo")))
			.extracting(entry -> entry.key(), entry -> entry.feature().category(),
				entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
			.containsExactly(Tuple.tuple("apollo.apollo", FeatureCategory.NETWORK, true));
	}
}
