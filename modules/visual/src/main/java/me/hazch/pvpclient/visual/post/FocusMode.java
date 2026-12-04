package me.hazch.pvpclient.visual.post;

/** What the depth of field focuses on. */
public enum FocusMode {
	AUTO("Automático (lo que miras)"),
	FIXED("Distancia fija");

	private final String label;

	FocusMode(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
