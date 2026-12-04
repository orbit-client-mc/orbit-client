package me.hazch.pvpclient.gui.screen;

import me.hazch.pvpclient.core.hud.HudAnchor;

/** Spanish names of the HUD anchors, for the editor's position readout. */
final class AnchorNames {

	private AnchorNames() {
	}

	static String of(HudAnchor anchor) {
		return switch (anchor) {
			case TOP_LEFT -> "Arriba izq.";
			case TOP_CENTER -> "Arriba";
			case TOP_RIGHT -> "Arriba der.";
			case MIDDLE_LEFT -> "Izquierda";
			case CENTER -> "Centro";
			case MIDDLE_RIGHT -> "Derecha";
			case BOTTOM_LEFT -> "Abajo izq.";
			case BOTTOM_CENTER -> "Abajo";
			case BOTTOM_RIGHT -> "Abajo der.";
		};
	}
}
