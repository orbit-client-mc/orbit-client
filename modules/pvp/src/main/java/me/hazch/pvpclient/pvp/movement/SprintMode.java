package me.hazch.pvpclient.pvp.movement;

/** How the sprint key behaves. Stored by constant name. */
public enum SprintMode {

	/** As in vanilla: sprint while the key is held. */
	NORMAL("Normal"),
	/** One press keeps the key down until the next press. */
	TOGGLE("Toggle"),
	/** The key counts as held all the time; vanilla still decides when sprinting may start. */
	ALWAYS("Siempre");

	private final String label;

	SprintMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** Whether the game should see the sprint key as down. */
	boolean isDown(boolean held, ToggleKey key) {
		return this == ALWAYS || key.isDown(held, this == TOGGLE);
	}
}
