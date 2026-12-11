package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class VisualModuleTest {

	@Test
	void showsLongTooltipsOnByDefault() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new VisualModule()));

		assertThat(registry.featuresOf(List.of("visual")))
				.extracting(entry -> entry.key(), entry -> entry.feature().category(),
						entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
				.containsExactly(Tuple.tuple("visual.tooltipScroll", FeatureCategory.VISUAL, true));
	}
}
