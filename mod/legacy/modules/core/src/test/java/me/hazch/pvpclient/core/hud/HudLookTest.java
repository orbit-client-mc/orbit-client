package me.hazch.pvpclient.core.hud;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

/** The look every HUD element shares: option keys, defaults and colour arithmetic. No config store is loaded. */
class HudLookTest {

	@Test
	void frameKeepsTheKeysThatPlayersAlreadySaved() {
		HudFrame frame = HudFrame.of("hud", "fps", false);

		assertThat(frame.options()).extracting(Option::path).containsExactly("hud.fpsBackground", "hud.fpsBackgroundColor",
			"hud.fpsBackgroundOpacity", "hud.fpsPadding", "hud.fpsBorder", "hud.fpsBorderColor");
	}

	@Test
	void anEmptyPrefixGivesPlainKeys() {
		HudFrame frame = HudFrame.of("scoreboard", "", true, 31, 0);
		HudTextStyle text = HudTextStyle.of("scoreboard", "", 0xFFFFFF, false);

		assertThat(frame.options()).extracting(Option::path).contains("scoreboard.background", "scoreboard.backgroundOpacity");
		assertThat(text.options()).extracting(Option::path)
			.startsWith("scoreboard.color", "scoreboard.shadow", "scoreboard.chroma")
			.contains("scoreboard.chromaSync", "scoreboard.chromaStyle");
	}

	@Test
	void textStyleKeepsItsSavedKeys() {
		assertThat(HudTextStyle.of("hud", "fps", 0xFFFFFF).options()).extracting(Option::path)
			.startsWith("hud.fpsColor", "hud.fpsShadow", "hud.fpsChroma");
	}

	@Test
	void theBoxTakesNoSpaceUntilItHasABackground() {
		assertThat(HudFrame.of("hud", "a", false).inset()).isZero();
		assertThat(HudFrame.of("hud", "b", true).inset()).isEqualTo(HudFrame.DEFAULT_PADDING);
		assertThat(HudFrame.NONE.inset()).isZero();
	}

	@Test
	void aBorderAddsItsOwnPixelSoItNeverCoversTheContent() {
		assertThat(HudFrame.inset(false, true, 0)).isEqualTo(1);
		assertThat(HudFrame.inset(true, true, 3)).isEqualTo(4);
		assertThat(HudFrame.inset(true, false, 3)).isEqualTo(3);
		assertThat(HudFrame.inset(false, false, 3)).isZero();
	}

	@Test
	void opacityBecomesTheAlphaOfTheColour() {
		assertThat(HudFrame.argb(100, 0x102030)).isEqualTo(0xFF102030);
		assertThat(HudFrame.argb(0, 0xFFFFFF)).isEqualTo(0x00FFFFFF);
		assertThat(HudFrame.argb(40, 0x000000) >>> 24).isEqualTo(102);
	}

	@Test
	void noFrameHasNothingToConfigure() {
		assertThat(HudFrame.NONE.options()).isEmpty();
		assertThat(HudFrame.NONE.settings()).isEmpty();
	}

	@Test
	void boxSettingsComeBeforeTextSettings() {
		HudFrame frame = HudFrame.of("hud", "c", false);
		HudTextStyle text = HudTextStyle.of("hud", "c", 0xFFFFFF);

		List<Setting> general = frame.settingsWith(text);

		assertThat(general).filteredOn(Setting::isShown).extracting(Setting::label).containsExactly("Fondo",
			"Color del fondo", "Opacidad del fondo", "Margen interior", "Borde", "Color del borde", "Color del texto",
			"Sombra del texto", "Arcoíris");
	}

	@Test
	void theSharedOptionsAreDeclaredOnceAndNeverByAnElement() {
		List<String> shared = HudRainbow.sharedOptions().stream().map(Option::path).toList();
		List<String> ofAnElement = HudTextStyle.of("hud", "fps", 0xFFFFFF).options().stream().map(Option::path).toList();

		assertThat(shared).hasSize(12).doesNotHaveDuplicates().doesNotContainAnyElementsOf(ofAnElement);
	}

	@Test
	void theRainbowChoicesOnlyShowWhileTheRainbowIsOn() {
		List<Setting> settings = HudTextStyle.of("hud", "fps", 0xFFFFFF).settings();

		assertThat(settings).filteredOn(Setting::isShown).extracting(setting -> setting.option().key())
			.containsExactly("fpsColor", "fpsShadow", "fpsChroma");
	}
}
