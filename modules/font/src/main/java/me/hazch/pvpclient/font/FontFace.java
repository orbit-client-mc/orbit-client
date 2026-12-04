package me.hazch.pvpclient.font;

import me.hazch.pvpclient.gui.render.UiFonts;

/** The fonts offered: the ones the client ships (Geist, from the screens) or a file of the player's. */
public enum FontFace {
	GEIST("Geist", UiFonts.Face.REGULAR),
	GEIST_BOLD("Gruesa", UiFonts.Face.SEMIBOLD),
	MONO("Mono", UiFonts.Face.MONO),
	FILE("Archivo propio", null);

	private final String label;
	private final UiFonts.Face bundled;

	FontFace(String label, UiFonts.Face bundled) {
		this.label = label;
		this.bundled = bundled;
	}

	public String label() {
		return label;
	}

	/** Null for {@link #FILE}. */
	UiFonts.Face bundled() {
		return bundled;
	}
}
