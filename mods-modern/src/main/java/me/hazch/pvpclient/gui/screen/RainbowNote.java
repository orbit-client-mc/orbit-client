package me.hazch.pvpclient.gui.screen;

import java.util.List;

import me.hazch.pvpclient.core.hud.RainbowSync;

/** The line under an element's rainbow settings that says what else they reach. */
final class RainbowNote {

	private RainbowNote() {
	}

	/**
	 * @param others the other elements that follow {@code sync} with their rainbow on
	 * @return the note, empty when there is nothing to say
	 */
	static String of(RainbowSync sync, List<String> others) {
		return switch (sync) {
			case INDIVIDUAL -> "";
			case GLOBAL -> "Estos ajustes valen para todos los elementos en Global.";
			case GROUP_A, GROUP_B, GROUP_C -> others.isEmpty()
				? "Pon otro elemento en " + sync.label() + " para sincronizarlos."
				: "Sincronizado con: " + String.join(", ", others) + ".";
		};
	}
}
