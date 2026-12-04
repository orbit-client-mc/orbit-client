package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PackTextDisplayTest {

	@Test
	void removesColourAndFormatCodesWithTheirLetter() {
		assertThat(PackText.display("§eHello §rWorld", 100)).isEqualTo("Hello World");
	}

	@Test
	void aCodeCutOffAtTheEndLeavesNothingBehind() {
		assertThat(PackText.display("Hello§", 100)).isEqualTo("Hello");
	}

	@Test
	void otherUnsafeCharactersStillBecomeQuestionMarks() {
		assertThat(PackText.display("bad\u0007bell", 100)).isEqualTo("bad?bell");
	}

	@Test
	void theLengthIsCapped() {
		assertThat(PackText.display("abcdefghij", 4)).isEqualTo("abcd...");
	}
}
