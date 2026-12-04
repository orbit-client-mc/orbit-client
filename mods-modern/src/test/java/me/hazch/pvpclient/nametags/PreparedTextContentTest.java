package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

class PreparedTextContentTest {
	/** A prepared text that emits one empty area per x position. */
	private static Font.PreparedText prepared(float... positions) {
		return new Font.PreparedText() {
			@Override
			public void visit(Font.GlyphVisitor visitor) {
				for (float x : positions) {
					visitor.acceptEmptyArea(new EmptyArea(x, 0, 4, 7, 9, Style.EMPTY));
				}
			}

			@Override
			public ScreenRectangle bounds() {
				return null;
			}
		};
	}

	private final RecordingFont recording = new RecordingFont();

	private Font.PreparedText preparedText(String text, int backgroundColor) {
		return recording.font.prepareText(Component.literal(text).getVisualOrderText(), 0, 0, -1, false, false,
				backgroundColor);
	}

	@Test
	void glyphsAndEffectsPreparedTwiceMatch() {
		assertThat(PreparedTextContent.matches(preparedText("ab", 0x40000000), preparedText("ab", 0x40000000)))
				.isTrue();
	}

	@Test
	void aDifferentGlyphDoesNotMatch() {
		assertThat(PreparedTextContent.matches(preparedText("ab", 0), preparedText("ac", 0))).isFalse();
	}

	@Test
	void aDifferentEffectDoesNotMatch() {
		// The background is an effect: the glyphs are the same in both.
		assertThat(PreparedTextContent.matches(preparedText("ab", 0x40000000), preparedText("ab", 0x80000000)))
				.isFalse();
	}

	@Test
	void textsThatEmitTheSameThingsMatch() {
		assertThat(PreparedTextContent.matches(prepared(0, 4), prepared(0, 4))).isTrue();
	}

	@Test
	void aMovedElementDoesNotMatch() {
		assertThat(PreparedTextContent.matches(prepared(0, 4), prepared(0, 5))).isFalse();
	}

	@Test
	void aMissingElementDoesNotMatch() {
		assertThat(PreparedTextContent.matches(prepared(0, 4), prepared(0))).isFalse();
	}
}
