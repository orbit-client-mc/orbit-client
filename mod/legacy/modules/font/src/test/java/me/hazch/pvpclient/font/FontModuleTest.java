package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;

import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.core.module.ModuleFeature;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class FontModuleTest {

	@Test
	void theCardIsTheOneTheFontBrowserOpensFrom() {
		FontModule module = new FontModule();

		assertThat(new ModuleFeature(module.id(), module.features().get(0)).key()).isEqualTo(FontCatalog.FEATURE_KEY);
	}

	@Test
	void theModuleDeclaresOneCardWithItsOptions() {
		assertThat(new FontModule().features()).singleElement().satisfies(feature -> {
			assertThat(feature.id()).isEqualTo("customFont");
			assertThat(feature.settings()).extracting(Setting::option)
				.allSatisfy(option -> assertThat(FontOptions.ALL).contains(option));
		});
	}

	@ParameterizedTest
	@EnumSource(value = FontFace.class, names = {"GEIST", "GEIST_BOLD", "MONO"})
	void everyBundledFaceCanBeLoaded(FontFace face) throws IOException, FontFormatException {
		Font font;
		try (InputStream in = face.openBundled()) {
			font = Font.createFont(Font.TRUETYPE_FONT, in);
		}

		assertThat(font.canDisplay('ñ')).isTrue();
	}
}
