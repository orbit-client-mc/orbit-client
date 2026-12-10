package me.hazch.pvpclient.core.hud;

/** How a rainbow moves. Stored by constant name. */
public enum RainbowStyle {

	/** All the text in one colour that keeps changing. */
	SOLID("Sólido"),
	/** The colours run along the text from left to right. */
	WAVE("Ola"),
	/** Each line in its own colour. */
	LINES("Líneas"),
	/** One colour at a time, jumping to the next. */
	STEPS("Saltos");

	private final String label;

	RainbowStyle(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
