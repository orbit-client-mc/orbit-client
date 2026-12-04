package me.hazch.pvpclient.visual.shaderpack.lang;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;

/**
 * The texts of a pack's {@code shaders/lang/*.lang} files: names and tooltips for its options, values, screens and
 * profiles. Anything the pack does not translate falls back to the raw name, or to the English text.
 */
public final class PackLang {

	private static final String LANG_FOLDER = "shaders/lang";
	private static final String EXTENSION = ".lang";
	private static final String FALLBACK_LOCALE = "en_us";

	private final Map<String, String> entries;

	private PackLang(Map<String, String> entries) {
		this.entries = entries;
	}

	public static PackLang parse(String text) {
		return new PackLang(read(text, new HashMap<>()));
	}

	/** English first, then {@code locale} on top of it; file names are matched ignoring case ({@code en_US.lang}). */
	public static PackLang load(PackSource pack, String locale) {
		Map<String, String> entries = new HashMap<>();
		String wanted = locale.toLowerCase(Locale.ROOT);
		readLocale(pack, FALLBACK_LOCALE, entries);
		if (!wanted.equals(FALLBACK_LOCALE)) {
			readLocale(pack, wanted, entries);
		}
		return new PackLang(entries);
	}

	public String optionLabel(String name) {
		return entries.getOrDefault("option." + name, name);
	}

	public Optional<String> optionComment(String name) {
		return Optional.ofNullable(entries.get("option." + name + ".comment"));
	}

	public String valueLabel(String option, String value) {
		return entries.getOrDefault("value." + option + "." + value, value);
	}

	public String prefix(String option) {
		return entries.getOrDefault("prefix." + option, "");
	}

	public String suffix(String option) {
		return entries.getOrDefault("suffix." + option, "");
	}

	public String screenLabel(String screen) {
		return entries.getOrDefault("screen." + screen, screen);
	}

	public Optional<String> screenComment(String screen) {
		return Optional.ofNullable(entries.get("screen." + screen + ".comment"));
	}

	public String profileLabel(String profile) {
		return entries.getOrDefault("profile." + profile, profile);
	}

	/** The tooltip of the profile selector itself. */
	public Optional<String> profileComment() {
		return Optional.ofNullable(entries.get("profile.comment"));
	}

	private static void readLocale(PackSource pack, String locale, Map<String, String> into) {
		for (String file : pack.list(LANG_FOLDER)) {
			if (file.toLowerCase(Locale.ROOT).equals(locale + EXTENSION)) {
				pack.readText(LANG_FOLDER + "/" + file).ifPresent(text -> read(text, into));
			}
		}
	}

	private static Map<String, String> read(String text, Map<String, String> into) {
		for (String line : (Iterable<String>) text.lines()::iterator) {
			String stripped = line.strip();
			int equals = stripped.indexOf('=');
			if (stripped.isEmpty() || stripped.startsWith("#") || equals <= 0) {
				continue;
			}
			into.put(stripped.substring(0, equals).strip(), stripped.substring(equals + 1).strip());
		}
		return into;
	}
}
