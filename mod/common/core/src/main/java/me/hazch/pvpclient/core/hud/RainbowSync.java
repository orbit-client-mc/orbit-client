package me.hazch.pvpclient.core.hud;

import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.module.Setting;

/** Whose rainbow settings an element follows. Stored by constant name. */
public enum RainbowSync {

	/** Its own. */
	INDIVIDUAL("Individual"),
	/** Those of a group: every element in it moves together. */
	GROUP_A("Grupo A"),
	GROUP_B("Grupo B"),
	GROUP_C("Grupo C"),
	/** The ones shared by every element that has not asked for something else. */
	GLOBAL("Global");

	private final String label;

	RainbowSync(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** The label in the game's language, under the key of its choice in the "Sincronizar" setting. */
	public String displayLabel() {
		return ClientLang.text(HudRainbow.SYNC_KEY + "." + Setting.camelCase(name()), label);
	}
}
