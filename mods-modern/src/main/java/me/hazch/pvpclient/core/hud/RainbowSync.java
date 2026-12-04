package me.hazch.pvpclient.core.hud;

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
}
