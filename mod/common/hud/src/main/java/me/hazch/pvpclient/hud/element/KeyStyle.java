package me.hazch.pvpclient.hud.element;

/** How each key of the keystrokes is drawn. Stored by constant name. */
public enum KeyStyle {

	/** A flat box. */
	FILLED("Relleno"),
	/** A box with its corners cut round. */
	ROUNDED("Redondeado"),
	/** Only the outline until the key is pressed. */
	OUTLINE("Contorno"),
	/** A raised key that sinks when pressed. */
	RAISED("Relieve"),
	/** No box: the label lights up. */
	BARE("Sin fondo");

	private final String label;

	KeyStyle(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** Whether the key has a box that fills with a colour. */
	public boolean hasFill() {
		return this != BARE;
	}

	/** Whether the box shows while the key is up, in the keys' colour. */
	public boolean hasIdleFill() {
		return this != BARE && this != OUTLINE;
	}
}
