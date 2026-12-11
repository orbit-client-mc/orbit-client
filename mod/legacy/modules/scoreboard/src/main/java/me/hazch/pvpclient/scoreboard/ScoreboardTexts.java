package me.hazch.pvpclient.scoreboard;

import me.hazch.pvpclient.core.lang.LangText;

/** The sample scoreboard the HUD editor shows when the server has none; keys under {@code text.scoreboard}. */
public final class ScoreboardTexts {

	// Preview
	public static final LangText PREVIEW_TITLE = LangText.of("text.scoreboard.preview.title", "SERVIDOR");
	public static final LangText PREVIEW_TEAM = LangText.of("text.scoreboard.preview.team", "Equipo: Rojo");
	public static final LangText PREVIEW_KILLS = LangText.of("text.scoreboard.preview.kills", "Bajas: 12");
	public static final LangText PREVIEW_ADDRESS = LangText.of("text.scoreboard.preview.address", "ejemplo.net");

	private ScoreboardTexts() {
	}
}
