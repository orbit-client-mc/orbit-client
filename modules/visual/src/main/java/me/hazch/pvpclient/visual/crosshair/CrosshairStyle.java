package me.hazch.pvpclient.visual.crosshair;

/** Shapes the custom crosshair can take. */
public enum CrosshairStyle {
	CROSS("Cruz"),
	CROSS_DOT("Cruz con punto"),
	T_SHAPE("En T"),
	DOT("Punto"),
	SQUARE("Cuadrado");

	private final String label;

	CrosshairStyle(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
