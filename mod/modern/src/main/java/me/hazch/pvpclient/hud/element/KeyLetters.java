package me.hazch.pvpclient.hud.element;

import java.util.Arrays;
import java.util.Objects;

import net.minecraft.client.KeyMapping;

/**
 * The letters shown on each movement key: the bound key's name in the game's language, cut to a few letters. The
 * game builds that name anew on every call, so it is kept until the binding or the language changes and drawing
 * every frame makes no garbage. Render thread only.
 */
final class KeyLetters {

	private final int maxLetters;
	/** The binding's saved key name each text was made for. */
	private final String[] keyNames;
	private final String[] shown;
	private String language;

	KeyLetters(int keys, int maxLetters) {
		this.maxLetters = maxLetters;
		this.keyNames = new String[keys];
		this.shown = new String[keys];
	}

	/** Forgets every text when the game's language changed since the last call. */
	void refresh(String selectedLanguage) {
		if (!Objects.equals(selectedLanguage, language)) {
			language = selectedLanguage;
			Arrays.fill(keyNames, null);
		}
	}

	String of(int key, KeyMapping binding) {
		String keyName = binding.saveString();
		if (!keyName.equals(keyNames[key])) {
			keyNames[key] = keyName;
			String name = binding.getTranslatedKeyMessage().getString();
			shown[key] = name.length() > maxLetters ? name.substring(0, maxLetters) : name;
		}
		return shown[key];
	}
}
