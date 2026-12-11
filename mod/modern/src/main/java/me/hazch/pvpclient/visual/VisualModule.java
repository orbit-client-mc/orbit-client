package me.hazch.pvpclient.visual;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;

/** The cards that change how the game looks. */
public final class VisualModule implements ClientModule {
	public static final Option.Bool TOOLTIP_SCROLL = Option.bool("visual", "tooltipScroll", true);

	@Override
	public String id() {
		return "visual";
	}

	@Override
	public List<Option<?>> options() {
		return List.of(TOOLTIP_SCROLL);
	}

	@Override
	public List<Feature> features() {
		return List.of(
				Feature.toggle("tooltipScroll", "Tooltips largos",
						"Si la descripción de un ítem no cabe, empieza por arriba y se desplaza con la rueda.",
						FeatureCategory.VISUAL, TOOLTIP_SCROLL));
	}

	/** Nothing to start: the mixins read the option while the game draws. */
	@Override
	public void initialize() {
	}
}
