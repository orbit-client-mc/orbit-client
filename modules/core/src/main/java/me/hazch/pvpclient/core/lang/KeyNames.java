package me.hazch.pvpclient.core.lang;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How the client's key bindings and their category are shown in the game's Controls screen. A binding is saved in
 * {@code options.txt} under the name it was registered with (Spanish), so that name never changes; the screen asks
 * the game to translate it, and the game asks here (see the gui module's {@code I18nMixin}).
 */
public final class KeyNames {

	private static final Map<String, LangText> NAMES = new ConcurrentHashMap<>();

	/** The Controls category of every client binding: the brand, the same in every language. */
	public static final String CATEGORY = "Orbit client";

	private KeyNames() {
	}

	/**
	 * Shows {@code registeredName} as {@code text}; registered with the binding.
	 *
	 * @return {@code registeredName}, to register the binding with
	 */
	public static String register(String registeredName, LangText text) {
		NAMES.put(registeredName, text);
		return registeredName;
	}

	/** The text for a registered name, or null when it is not one of the client's. */
	public static String display(String registeredName) {
		LangText text = NAMES.get(registeredName);
		return text == null ? null : text.get();
	}
}
