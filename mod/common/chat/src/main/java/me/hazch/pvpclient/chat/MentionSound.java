package me.hazch.pvpclient.chat;

/** The game sounds offered for a mention; a resource pack that changes one changes it here too. */
public enum MentionSound {
	ORB("XP", "random.orb"),
	LEVEL_UP("Nivel", "random.levelup"),
	PLING("Nota", "note.pling"),
	ARROW("Flecha", "random.successful_hit"),
	ANVIL("Yunque", "random.anvil_land");

	private final String label;
	private final String soundId;

	MentionSound(String label, String soundId) {
		this.label = label;
		this.soundId = soundId;
	}

	public String label() {
		return label;
	}

	/** The name in 1.8.9's {@code sounds.json}; newer versions map each choice to their own sound. */
	public String soundId() {
		return soundId;
	}
}
