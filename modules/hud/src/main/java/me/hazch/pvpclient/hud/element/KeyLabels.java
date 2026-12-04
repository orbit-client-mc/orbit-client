package me.hazch.pvpclient.hud.element;

/** What is written on the four movement keys. Stored by constant name. */
enum KeyLabels {

	/** The keys they are bound to. */
	LETTERS("Letras"),
	/** An arrow for each direction. */
	ARROWS("Flechas"),
	/** Nothing. */
	HIDDEN("Ocultas");

	private final String label;

	KeyLabels(String label) {
		this.label = label;
	}

	String label() {
		return label;
	}
}
