package me.hazch.pvpclient.gui.screen;

import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.gui.GuiTexts;

/** Names of the HUD anchors in the game's language, for the editor's position readout. */
public final class AnchorNames {

	private AnchorNames() {
	}

	public static String of(HudAnchor anchor) {
		return switch (anchor) {
			case TOP_LEFT -> GuiTexts.TOP_LEFT.get();
			case TOP_CENTER -> GuiTexts.TOP_CENTER.get();
			case TOP_RIGHT -> GuiTexts.TOP_RIGHT.get();
			case MIDDLE_LEFT -> GuiTexts.MIDDLE_LEFT.get();
			case CENTER -> GuiTexts.MIDDLE_CENTER.get();
			case MIDDLE_RIGHT -> GuiTexts.MIDDLE_RIGHT.get();
			case BOTTOM_LEFT -> GuiTexts.BOTTOM_LEFT.get();
			case BOTTOM_CENTER -> GuiTexts.BOTTOM_CENTER.get();
			case BOTTOM_RIGHT -> GuiTexts.BOTTOM_RIGHT.get();
		};
	}
}
