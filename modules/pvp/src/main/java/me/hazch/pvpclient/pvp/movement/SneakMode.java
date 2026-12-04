package me.hazch.pvpclient.pvp.movement;

/** How the sneak key behaves. Stored by constant name. */
public enum SneakMode {

	/** As in vanilla: sneak while the key is held. */
	NORMAL("Normal"),
	/** One press keeps the player sneaking until the next press. */
	TOGGLE("Toggle");

	private final String label;

	SneakMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
