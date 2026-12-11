package me.hazch.pvpclient.nametags;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.font.TextRenderable;

/** What a prepared text actually emits, to check a reused one against a freshly prepared one. */
final class PreparedTextContent {
	private PreparedTextContent() {
	}

	/** Glyphs, effects and empty areas are records in the game, so this compares positions and colours. */
	static boolean matches(Font.PreparedText first, Font.PreparedText second) {
		return emitted(first).equals(emitted(second));
	}

	private static List<Object> emitted(Font.PreparedText text) {
		List<Object> elements = new ArrayList<>();
		text.visit(new Font.GlyphVisitor() {
			@Override
			public void acceptGlyph(TextRenderable.Styled glyph) {
				elements.add(glyph);
			}

			@Override
			public void acceptEffect(TextRenderable effect) {
				elements.add(effect);
			}

			@Override
			public void acceptEmptyArea(EmptyArea area) {
				elements.add(area);
			}
		});
		return elements;
	}
}
