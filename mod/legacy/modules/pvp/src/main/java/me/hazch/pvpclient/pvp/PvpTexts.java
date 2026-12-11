package me.hazch.pvpclient.pvp;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the movement status element; keys under {@code text.pvp}. */
public final class PvpTexts {

	// Movement status
	public static final LangText SPRINT_LATCHED = LangText.of("text.pvp.movement.sprintLatched", "Sprint fijado");
	public static final LangText SPRINT_ALWAYS = LangText.of("text.pvp.movement.sprintAlways", "Sprint automático");
	public static final LangText SNEAK_LATCHED = LangText.of("text.pvp.movement.sneakLatched", "Agachado fijado");

	private PvpTexts() {
	}
}
