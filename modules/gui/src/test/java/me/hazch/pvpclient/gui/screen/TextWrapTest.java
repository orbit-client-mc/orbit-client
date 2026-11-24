package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

class TextWrapTest {

	/** One unit per character. */
	private static final ToIntFunction<String> WIDTH = String::length;

	@Test
	void keepsShortTextOnOneLine() {
		assertThat(TextWrap.wrap("Nubes en caché", 20, 2, WIDTH)).containsExactly("Nubes en caché");
	}

	@Test
	void breaksBetweenWords() {
		assertThat(TextWrap.wrap("uno dos tres cuatro", 8, 3, WIDTH)).containsExactly("uno dos", "tres", "cuatro");
	}

	@Test
	void endsTheLastAllowedLineWithAnEllipsis() {
		List<String> lines = TextWrap.wrap("uno dos tres cuatro cinco", 8, 2, WIDTH);

		assertThat(lines).containsExactly("uno dos", "tres…");
		assertThat(lines).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(8));
	}

	@Test
	void cutsAWordLongerThanTheLine() {
		assertThat(TextWrap.wrap("Supercalifragilístico", 6, 2, WIDTH)).containsExactly("Super…");
	}
}
