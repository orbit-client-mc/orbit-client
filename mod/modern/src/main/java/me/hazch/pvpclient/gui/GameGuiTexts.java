package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the screens that only the 26.x client has, or words its own way; the rest are in {@link GuiTexts}. */
public final class GameGuiTexts {

	public static final LangText MODULES_TITLE = LangText.of("text.gui.modules.title", "Módulos de Orbit");
	public static final LangText HUD_TITLE = LangText.of("text.gui.hud.title", "Editor del HUD de Orbit");
	public static final LangText NO_ELEMENTS = LangText.of("text.gui.hud.noElements",
		"Orbit todavía no tiene elementos de HUD.");
	/** Not 1.8.9's keyConflict: here every binding on a key still works, they only get in each other's way. */
	public static final LangText KEY_SHARED = LangText.of("text.gui.settings.keyShared",
		"Repetida con {0}: pueden estorbarse.");

	private GameGuiTexts() {
	}
}
