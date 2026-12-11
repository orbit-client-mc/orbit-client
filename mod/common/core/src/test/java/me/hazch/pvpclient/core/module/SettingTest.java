package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.core.config.Option;
import org.junit.jupiter.api.Test;

class SettingTest {

	private enum Corner { TOP_LEFT, BOTTOM_RIGHT }

	@Test
	void keysComeFromTheOption() {
		Setting setting = Setting.of(Option.choice("hud", "fpsCorner", Corner.class, Corner.TOP_LEFT), "Esquina",
			corner -> corner == Corner.TOP_LEFT ? "Arriba" : "Abajo");

		assertThat(setting.labelKey()).isEqualTo("setting.hud.fpsCorner");
		assertThat(setting.choiceKey(Corner.BOTTOM_RIGHT)).isEqualTo("setting.hud.fpsCorner.bottomRight");
		assertThat(setting.withLabelKey("setting.frame.corner").choiceKey(Corner.TOP_LEFT))
			.isEqualTo("setting.frame.corner.topLeft");
	}

	@Test
	void withoutLanguageFilesTheDeclaredTextsShow() {
		Setting choice = Setting.of(Option.choice("hud", "c", Corner.class, Corner.TOP_LEFT), "Esquina",
			corner -> corner == Corner.TOP_LEFT ? "Arriba" : "Abajo");
		Setting unit = Setting.of(Option.intRange("hud", "f", 1, 10, 2), "Cada", "fotogramas");

		assertThat(choice.displayLabel()).isEqualTo("Esquina");
		assertThat(choice.displayValue(Corner.BOTTOM_RIGHT)).isEqualTo("Abajo");
		assertThat(unit.displayValue(3)).isEqualTo("3 fotogramas");
	}

	@Test
	void onlyWordUnitsAreTranslated() {
		assertThat(Setting.translatesUnit("fotogramas")).isTrue();
		assertThat(Setting.translatesUnit("% de la distancia")).isTrue();
		assertThat(Setting.translatesUnit("%")).isFalse();
		assertThat(Setting.translatesUnit("px")).isFalse();
	}

	@Test
	void constantsBecomeCamelCase() {
		assertThat(Setting.camelCase("BOTTOM_RIGHT")).isEqualTo("bottomRight");
		assertThat(Setting.camelCase("X2")).isEqualTo("x2");
		assertThat(Setting.camelCase("OFF")).isEqualTo("off");
	}
}
