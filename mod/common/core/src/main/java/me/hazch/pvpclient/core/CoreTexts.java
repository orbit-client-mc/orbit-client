package me.hazch.pvpclient.core;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts core writes itself; keys under {@code text.core}. */
public final class CoreTexts {

	// Key names the client writes instead of the game
	public static final LangText KEY_NONE = LangText.of("text.core.key.none", "Sin tecla");
	public static final LangText KEY_LEFT_CTRL = LangText.of("text.core.key.leftCtrl", "Ctrl izq.");
	public static final LangText KEY_RIGHT_CTRL = LangText.of("text.core.key.rightCtrl", "Ctrl der.");
	public static final LangText KEY_LEFT_SHIFT = LangText.of("text.core.key.leftShift", "Shift izq.");
	public static final LangText KEY_RIGHT_SHIFT = LangText.of("text.core.key.rightShift", "Shift der.");
	public static final LangText KEY_LEFT_ALT = LangText.of("text.core.key.leftAlt", "Alt izq.");
	public static final LangText KEY_RIGHT_ALT = LangText.of("text.core.key.rightAlt", "Alt der.");
	public static final LangText KEY_SPACE = LangText.of("text.core.key.space", "Espacio");
	public static final LangText KEY_LEFT_CLICK = LangText.of("text.core.key.leftClick", "Clic izq.");
	public static final LangText KEY_RIGHT_CLICK = LangText.of("text.core.key.rightClick", "Clic der.");
	public static final LangText KEY_MIDDLE_CLICK = LangText.of("text.core.key.middleClick", "Clic central");
	public static final LangText KEY_MOUSE_BUTTON = LangText.of("text.core.key.mouseButton", "Ratón {0}");

	private CoreTexts() {
	}
}
