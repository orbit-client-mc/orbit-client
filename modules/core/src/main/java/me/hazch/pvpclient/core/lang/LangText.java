package me.hazch.pvpclient.core.lang;

import java.util.Objects;

/**
 * One text of the client: its key in the language files and the Spanish it shows when no file has it. Declare it once,
 * as a constant of the module's {@code *Texts} catalog, and ask for it where it is drawn, never when something is
 * built: {@link #get()} follows the game language and downloaded files, and keeps the resolved text until either
 * changes, so asking every frame costs a counter check.
 *
 * <p>Texts with values use numbered markers, {@code "{0} FPS"}, filled by {@link #format}. Markers are replaced as
 * plain text (never through {@code String.format}), so a translation with a stray {@code %} or a missing marker can
 * only look wrong, not throw.
 */
public final class LangText {

	private static final int MAX_MARKERS = 10;

	/** The resolved text and the revision it belongs to, swapped as one. */
	private record Resolved(int revision, String text) {
	}

	private final String key;
	private final String fallback;
	private volatile Resolved resolved;

	private LangText(String key, String fallback) {
		this.key = key;
		this.fallback = fallback;
	}

	/** @param fallback the Spanish text, shown when no language file has {@code key} */
	public static LangText of(String key, String fallback) {
		if (key == null || !LangFile.isValidKey(key)) {
			throw new IllegalArgumentException("Not a language key: " + key);
		}
		if (fallback == null || fallback.isEmpty()) {
			throw new IllegalArgumentException("A text needs its Spanish fallback: " + key);
		}
		return new LangText(key, fallback);
	}

	public String key() {
		return key;
	}

	public String fallback() {
		return fallback;
	}

	/** The text in the game's language. */
	public String get() {
		int revision = ClientLang.revision();
		Resolved current = resolved;
		if (current == null || current.revision() != revision) {
			current = new Resolved(revision, ClientLang.text(key, fallback));
			resolved = current;
		}
		return current.text();
	}

	/** The text with {@code {0}}, {@code {1}}… replaced by the values, in order. Builds a new string every call. */
	public String format(Object... values) {
		return fill(get(), values);
	}

	/** Replaces the markers of {@code template}; markers without a value stay as they are. */
	public static String fill(String template, Object... values) {
		Objects.requireNonNull(values, "values");
		if (template.indexOf('{') < 0) {
			return template;
		}
		StringBuilder out = new StringBuilder(template.length() + 16);
		int at = 0;
		while (at < template.length()) {
			char c = template.charAt(at);
			if (c == '{' && at + 2 < template.length() && template.charAt(at + 2) == '}') {
				int index = template.charAt(at + 1) - '0';
				if (index >= 0 && index < MAX_MARKERS && index < values.length) {
					out.append(values[index]);
					at += 3;
					continue;
				}
			}
			out.append(c);
			at++;
		}
		return out.toString();
	}

	@Override
	public String toString() {
		return "LangText[" + key + "]";
	}
}
