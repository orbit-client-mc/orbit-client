package me.hazch.pvpclient.core.lang;

import java.util.Objects;

/**
 * The client's texts in the game's language (see {@link LangService}). Until {@link #install} runs, as in tests,
 * every lookup gives the declared text.
 */
public final class ClientLang {

	private static volatile LangService service;

	private ClientLang() {
	}

	public static void install(LangService installed) {
		service = Objects.requireNonNull(installed, "installed");
	}

	public static String text(String key, String fallback) {
		LangService current = service;
		return current == null ? fallback : current.text(key, fallback);
	}
}
