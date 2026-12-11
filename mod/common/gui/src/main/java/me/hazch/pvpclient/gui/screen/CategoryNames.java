package me.hazch.pvpclient.gui.screen;

import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.gui.GuiTexts;
import me.hazch.pvpclient.gui.render.Icon;

/** How each {@link FeatureCategory} is labelled and drawn on the module screen. */
public final class CategoryNames {

	private CategoryNames() {
	}

	/** @param all label for a null category (every category) */
	public static String of(FeatureCategory category, String all) {
		if (category == null) {
			return all;
		}
		return switch (category) {
			case PERFORMANCE -> GuiTexts.PERFORMANCE.get();
			case PVP -> GuiTexts.PVP.get();
			case VISUAL -> GuiTexts.VISUAL.get();
			case HUD -> GuiTexts.HUD.get();
			case NETWORK -> GuiTexts.NETWORK.get();
			case OTHER -> GuiTexts.OTHER.get();
		};
	}

	public static Icon icon(FeatureCategory category) {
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
