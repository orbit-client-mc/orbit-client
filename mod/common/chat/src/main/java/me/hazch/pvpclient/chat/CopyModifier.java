package me.hazch.pvpclient.chat;

/**
 * The key held with the right click to copy a message. A choice and not a key binding: in 1.8.9 a key reaches only
 * one binding, so one of ours on Ctrl would take it from sprinting, and as a choice the same option works in both
 * clients. Each client reads whether the key is down its own way.
 */
public enum CopyModifier {
	CTRL("Ctrl"),
	SHIFT("Shift"),
	ALT("Alt");

	private final String label;

	CopyModifier(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
