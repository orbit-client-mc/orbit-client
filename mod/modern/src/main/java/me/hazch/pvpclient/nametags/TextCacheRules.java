package me.hazch.pvpclient.nametags;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

/** Decides whether equal components are certain to keep drawing the same thing. */
final class TextCacheRules {
	private TextCacheRules() {
	}

	/**
	 * Only literal text and translations, in ordinary fonts. Anything else (key names, sprites, player
	 * heads...) can change what it shows while the component stays equal. Translations depend on the
	 * language, so the cache is cleared when it changes.
	 */
	static boolean isStable(Component text) {
		if (!(text.getStyle().getFont() instanceof FontDescription.Resource)) {
			return false;
		}
		if (text.getContents() instanceof TranslatableContents translation) {
			for (Object argument : translation.getArgs()) {
				if (!isStableArgument(argument)) {
					return false;
				}
			}
		} else if (!(text.getContents() instanceof PlainTextContents)) {
			return false;
		}
		for (Component sibling : text.getSiblings()) {
			if (!isStable(sibling)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isStableArgument(Object argument) {
		if (argument instanceof Component component) {
			return isStable(component);
		}
		return argument instanceof String || argument instanceof Number || argument instanceof Boolean;
	}

	/**
	 * Obfuscated text picks random glyphs every time it is prepared. This looks at the final sequence, so
	 * it also sees the legacy {@code §k} code written inside a literal. What {@code accept} returns is not
	 * used: the default {@code Language} returns the opposite of the client one.
	 */
	static boolean isObfuscated(FormattedCharSequence sequence) {
		boolean[] found = {false};
		sequence.accept((index, style, codePoint) -> {
			found[0] |= style.isObfuscated();
			return !found[0];
		});
		return found[0];
	}
}
