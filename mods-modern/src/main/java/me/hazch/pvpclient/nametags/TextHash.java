package me.hazch.pvpclient.nametags;

import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * A cheap hash of a component. Equal components must hash the same, but a hash may read less than
 * {@code equals} does: it takes the text, the colour and the insertion, which {@code equals} compares
 * too, and skips the rest. Hashing the whole style walked hover and click events, built again with
 * every entity name.
 */
final class TextHash {
	private TextHash() {
	}

	static int of(Component text) {
		Style style = text.getStyle();
		TextColor color = style.getColor();
		int hash = ofContents(text.getContents());
		hash = 31 * hash + (color == null ? 0 : color.getValue());
		// An entity's name has its id here (a player's, the profile name): repeated hologram lines differ.
		hash = 31 * hash + Objects.hashCode(style.getInsertion());
		for (Component sibling : text.getSiblings()) {
			hash = 31 * hash + of(sibling);
		}
		return hash;
	}

	/** Other kinds of contents are never cached, so what they add to the hash does not matter. */
	private static int ofContents(ComponentContents contents) {
		if (contents instanceof PlainTextContents plain) {
			return plain.text().hashCode();
		}
		if (contents instanceof TranslatableContents translation) {
			return translation.getKey().hashCode();
		}
		return 0;
	}
}
