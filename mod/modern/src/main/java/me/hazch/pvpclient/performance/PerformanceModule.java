package me.hazch.pvpclient.performance;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;

/** The cards of Orbit's own performance work. */
public final class PerformanceModule implements ClientModule {
	public static final Option.Bool NAME_TAG_CACHE = Option.bool("performance", "nameTagCache", true);

	@Override
	public String id() {
		return "performance";
	}

	@Override
	public List<Option<?>> options() {
		return List.of(NAME_TAG_CACHE);
	}

	@Override
	public List<Feature> features() {
		return List.of(
				Feature.toggle("nameTagCache", "Caché de nombres",
						"Reutiliza el texto ya preparado de los nombres para dibujarlos en menos tiempo.",
						FeatureCategory.PERFORMANCE, NAME_TAG_CACHE));
	}

	/** Nothing to start: the mixins read the options while the game draws. */
	@Override
	public void initialize() {
	}
}
