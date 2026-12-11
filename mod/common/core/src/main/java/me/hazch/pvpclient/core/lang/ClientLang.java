package me.hazch.pvpclient.core.lang;

import java.util.Objects;

/**
 * The client's texts in the game's language (see {@link LangService}). Until {@link #install} runs, as in tests,
 * every lookup gives the declared text. Most code holds a {@link LangText} instead of calling this directly.
 */
public final class ClientLang {

	private static volatile LangService service;

	private ClientLang() {
	}

	public static void install(LangService installed) {
		service = Objects.requireNonNull(installed, "installed");
	}

	/** Back to declared texts only; for tests. */
	static void reset() {
		service = null;
	}

	public static String text(String key, String fallback) {
		LangService current = service;
		return current == null ? fallback : current.text(key, fallback);
	}

	/** Changes whenever {@link #text} could give another result; see {@link LangService#revision()}. */
	public static int revision() {
		LangService current = service;
		return current == null ? 0 : current.revision();
	}
}
