package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the screens that only the 1.8.9 client has, or words its own way; the rest are in {@link GuiTexts}. */
public final class GameGuiTexts {

	public static final LangText KEY_CONFLICT = LangText.of("text.gui.settings.keyConflict",
		"Repetida con {0}: en 1.8 solo una de ellas funciona.");
	public static final LangText KEY_MODULES = LangText.of("text.gui.key.modules", "Módulos");
	public static final LangText SERVER_LIST = LangText.of("text.gui.menu.serverList", "Lista de servidores");

	private GameGuiTexts() {
	}
}
