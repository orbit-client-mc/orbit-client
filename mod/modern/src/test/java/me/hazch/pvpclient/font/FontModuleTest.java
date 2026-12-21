package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import me.hazch.pvpclient.core.font.FontCatalog;
import me.hazch.pvpclient.core.module.ModuleFeature;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.font.download.Sfnt;
import org.junit.jupiter.api.Test;

class FontModuleTest {

	@Test
	void theCardIsTheOneTheFontBrowserOpensFrom() {
		FontModule module = new FontModule();

		assertThat(new ModuleFeature(module.id(), module.features().get(0)).key()).isEqualTo(FontCatalog.FEATURE_KEY);
	}

	@Test
	void theCardOffersItsOptionsButNotSmoothingWhichTheGameAlwaysDoes() {
		assertThat(new FontModule().features()).singleElement().satisfies(feature -> {
			assertThat(feature.id()).isEqualTo("customFont");
			assertThat(feature.settings()).extracting(Setting::option)
				.allSatisfy(option -> assertThat(FontOptions.ALL).contains(option))
				.doesNotContain(FontOptions.SMOOTH);
		});
	}

	@Test
	void everyBundledFaceIsATrueTypeFontOfTheJar() {
		Arrays.stream(FontFace.values()).filter(face -> face.bundled() != null).forEach(face -> {
			try (InputStream in = face.openBundled()) {
				assertThat(Sfnt.hasTrueTypeOutlines(in.readAllBytes())).as(face.name()).isTrue();
			} catch (IOException e) {
				throw new AssertionError(face.name(), e);
			}
		});
	}
}
