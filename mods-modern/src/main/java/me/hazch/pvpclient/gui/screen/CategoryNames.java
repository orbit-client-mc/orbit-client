package me.hazch.pvpclient.gui.screen;

import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.gui.render.Icon;

/** How each {@link FeatureCategory} is labelled and drawn on the module screen. */
final class CategoryNames {

	private CategoryNames() {
	}

	/** @param all label for a null category (every category) */
	static String of(FeatureCategory category, String all) {
		if (category == null) {
			return all;
		}
		return switch (category) {
			case PERFORMANCE -> "Rendimiento";
			case PVP -> "PvP";
			case VISUAL -> "Visual";
			case HUD -> "HUD";
			case NETWORK -> "Red";
			case OTHER -> "Otros";
		};
	}

	static Icon icon(FeatureCategory category) {
		return switch (category) {
			case PERFORMANCE -> Icon.GAUGE;
			case PVP -> Icon.SWORD;
			case VISUAL -> Icon.EYE;
			case HUD -> Icon.LAYOUT;
			case NETWORK -> Icon.ACTIVITY;
			case OTHER -> Icon.SLIDERS;
		};
	}
}
