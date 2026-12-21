package me.hazch.pvpclient.core.font;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FontTextsTest {

	@Test
	void namesEveryOfferedFilterAndKeepsTheCatalogsOwnWords() {
		assertThat(FontListing.CATEGORIES).allSatisfy(category ->
			assertThat(FontTexts.category(category)).isNotEqualTo(category).isNotBlank());
		assertThat(FontTexts.category(null)).isEqualTo(FontTexts.FONT_ALL.get());
		assertThat(FontTexts.category("other")).isEqualTo("other");
	}

	@Test
	void anUnknownProblemReadsAsAFailedDownload() {
		assertThat(FontTexts.problem(null)).isEqualTo(FontTexts.FONT_DOWNLOAD_FAILED.get());
		assertThat(FontTexts.problem(FontCatalog.Problem.TOO_BIG)).isEqualTo(FontTexts.FONT_TOO_BIG.get());
	}
}
