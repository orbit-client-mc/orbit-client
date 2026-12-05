package me.hazch.pvpclient.core.lang;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LangCodesTest {

	@Test
	void aRegionalLanguageFallsBackToItsLanguageThenToEnglish() {
		assertThat(LangCodes.chain("es_AR")).containsExactly("es_ar", "es", "en");
	}

	@Test
	void englishIsNotListedTwice() {
		assertThat(LangCodes.chain("en_US")).containsExactly("en_us", "en");
		assertThat(LangCodes.chain("en")).containsExactly("en");
	}

	@Test
	void aCodeThatCouldNameAnotherPathIsIgnored() {
		assertThat(LangCodes.chain("../es")).containsExactly("en");
		assertThat(LangCodes.chain("es/../../x")).containsExactly("en");
		assertThat(LangCodes.chain("")).containsExactly("en");
		assertThat(LangCodes.chain(null)).containsExactly("en");
	}

	@Test
	void onlyTidyCodesAreValid() {
		assertThat(LangCodes.isValid("es")).isTrue();
		assertThat(LangCodes.isValid("pt_br")).isTrue();
		assertThat(LangCodes.isValid("ES")).isFalse();
		assertThat(LangCodes.isValid("es.json")).isFalse();
	}

	@Test
	void windowsDeviceNamesAreNotLanguages() {
		assertThat(LangCodes.isValid("con")).isFalse();
		assertThat(LangCodes.isValid("nul")).isFalse();
		assertThat(LangCodes.chain("aux")).containsExactly("en");
	}
}
