package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.core.config.Option;
import org.junit.jupiter.api.Test;

class SettingValuesTest {

	private static final Option.IntRange OPACITY = Option.intRange("hud", "opacity", 0, 100, 40);

	@Test
	void sliderFractionMapsToTheNearestValue() {
		assertThat(SettingValues.fromFraction(OPACITY, 0.0)).isZero();
		assertThat(SettingValues.fromFraction(OPACITY, 0.404)).isEqualTo(40);
		assertThat(SettingValues.fromFraction(OPACITY, 1.5)).isEqualTo(100);
		assertThat(SettingValues.fromFraction(OPACITY, -1)).isZero();
	}

	@Test
	void valueMapsBackToItsFraction() {
		assertThat(SettingValues.toFraction(OPACITY, 25)).isEqualTo(0.25);
		assertThat(SettingValues.toFraction(Option.intRange("a", "b", 3, 3, 3), 3)).isZero();
	}

	@Test
	void customColourIsOfferedAfterThePalette() {
		assertThat(SettingValues.swatches(0xFFFFFF)).isEqualTo(SettingValues.PALETTE);
		assertThat(SettingValues.swatches(0x123456)).endsWith(0x123456).hasSize(SettingValues.PALETTE.size() + 1);
	}

	@Test
	void hexIsUpperCaseWithHash() {
		assertThat(SettingValues.hex(0xabcdef)).isEqualTo("#ABCDEF");
	}
}
