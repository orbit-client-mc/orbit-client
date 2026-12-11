package me.hazch.pvpclient.performance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class PerformanceModuleTest {

	@Test
	void showsTheNameCacheOnByDefault() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new PerformanceModule()));

		assertThat(registry.featuresOf(List.of("performance")))
				.extracting(entry -> entry.key(), entry -> entry.feature().category(),
						entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
				.containsExactly(Tuple.tuple("performance.nameTagCache", FeatureCategory.PERFORMANCE, true));
	}
}
