package me.hazch.pvpclient.security;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts the security guards show to the player; keys under {@code text.security}. */
public final class SecurityTexts {

	// Server resource pack download screen
	public static final LangText PACK_TITLE = LangText.of("text.security.pack.title",
		"Descargando paquete de recursos");
	public static final LangText PACK_REQUEST = LangText.of("text.security.pack.request", "Enviando solicitud...");
	public static final LangText PACK_FILE = LangText.of("text.security.pack.file", "Descargando archivo ({0} MB)...");

	// Texts from the server
	public static final LangText BLOCKED_TEXT = LangText.of("text.security.text.blocked",
		"[bloqueado: texto demasiado grande]");

	private SecurityTexts() {
	}
}
