package me.hazch.pvpclient.visual.freelook;

/** How the freelook key works. */
public enum FreelookMode {
	/** Only while the key is held. */
	HOLD("Mantener"),
	/** One press starts it, the next one ends it. */
	TOGGLE("Alternar");

	private final String label;

	FreelookMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
