package me.hazch.pvpclient.core.lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Language codes as the files are named: the game's {@code es_AR} becomes {@code es_ar}. */
public final class LangCodes {

	/** Shown when nothing more specific has the text. */
	public static final String FALLBACK = "en";

	/** Also what keeps a code from naming any other file or address. */
	private static final Pattern CODE = Pattern.compile("[a-z]{2,3}(_[a-z0-9]{2,8})?");

	/** Names Windows keeps for devices, even with an extension: {@code con.json} is the console. */
	private static final Set<String> DEVICES = Set.of("con", "nul", "aux", "prn");

	private LangCodes() {
	}

	public static boolean isValid(String code) {
		return code != null && CODE.matcher(code).matches() && !DEVICES.contains(code);
	}

	/** The codes to look in, most specific first: {@code es_AR} gives {@code es_ar, es, en}. */
	public static List<String> chain(String gameLanguage) {
		List<String> chain = new ArrayList<>(3);
		String code = gameLanguage == null ? "" : gameLanguage.strip().toLowerCase(Locale.ROOT);
		if (isValid(code)) {
			chain.add(code);
			int underscore = code.indexOf('_');
			if (underscore > 0) {
				chain.add(code.substring(0, underscore));
			}
		}
		if (!chain.contains(FALLBACK)) {
			chain.add(FALLBACK);
		}
		return List.copyOf(chain);
	}
}
