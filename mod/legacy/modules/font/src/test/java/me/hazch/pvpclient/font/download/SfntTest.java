package me.hazch.pvpclient.font.download;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SfntTest {

	static byte[] minimalFont() {
		return SfntFile.bytes();
	}

	@Test
	void acceptsTheHeadersOfTrueTypeAndOpenTypeFonts() {
		byte[] open = minimalFont();
		open[0] = 'O';
		open[1] = 'T';
		open[2] = 'T';
		open[3] = 'O';

		assertThat(Sfnt.looksValid(minimalFont())).isTrue();
		assertThat(Sfnt.looksValid(open)).isTrue();
	}

	@Test
	void refusesTextEmptyAndTruncatedData() {
		assertThat(Sfnt.looksValid(new byte[0])).isFalse();
		assertThat(Sfnt.looksValid("<!DOCTYPE html><html>".getBytes())).isFalse();
		assertThat(Sfnt.looksValid(java.util.Arrays.copyOf(minimalFont(), 20))).isFalse();
	}

	@Test
	void refusesATableCountThatCannotBeTrue() {
		byte[] none = minimalFont();
		none[5] = 0;
		byte[] many = minimalFont();
		many[4] = 0x7F;

		assertThat(Sfnt.looksValid(none)).isFalse();
		assertThat(Sfnt.looksValid(many)).isFalse();
	}
}
