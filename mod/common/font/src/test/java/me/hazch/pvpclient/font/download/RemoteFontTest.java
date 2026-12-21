package me.hazch.pvpclient.font.download;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class RemoteFontTest {

	@ParameterizedTest
	@ValueSource(strings = {"", "../x", "a/b", "a\\b", "A", "a b", "a%2f", "-a", "a-", "a--b", "a.b", "é", "a\u0000",
		"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
	void refusesIdsThatAreNotSlugs(String id) {
		assertThat(RemoteFont.isValidId(id)).isFalse();
		assertThatThrownBy(() -> RemoteFont.unpinned(id)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void refusesNullId() {
		assertThat(RemoteFont.isValidId(null)).isFalse();
	}

	@Test
	void unpinnedFontsPointToTheLatestFileOnTheCdnOnly() {
		RemoteFont font = RemoteFont.unpinned("open-sans");

		assertThat(font.isPinned()).isFalse();
		assertThat(font.address().toString())
			.isEqualTo("https://cdn.jsdelivr.net/fontsource/fonts/open-sans@latest/latin-400-normal.ttf");
		assertThat(font.fileName()).isEqualTo("open-sans-latest.ttf");
	}

	@Test
	void refusesVersionsAndHashesOfTheWrongShape() {
		assertThatThrownBy(() -> new RemoteFont("a", "1.0", "")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new RemoteFont("a", "../1.0.0", "")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new RemoteFont("a", "1.0.0", "ABC")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void anUnpinnedFontOnlyNeedsTheShapeOfAFontFile() {
		RemoteFont font = RemoteFont.unpinned("a");

		assertThat(font.matches(SfntTest.minimalFont())).isTrue();
		assertThat(font.matches("<html>not a font</html>".getBytes())).isFalse();
	}

	@Test
	void aPinnedFontNeedsExactlyItsHash() {
		byte[] data = SfntTest.minimalFont();
		RemoteFont font = new RemoteFont("a", "1.0.0", RemoteFont.sha256Of(data));

		assertThat(font.matches(data)).isTrue();
		data[20] ^= 1;
		assertThat(font.matches(data)).isFalse();
	}
}
