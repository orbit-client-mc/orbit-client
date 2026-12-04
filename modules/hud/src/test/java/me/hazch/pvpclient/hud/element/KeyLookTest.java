package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KeyLookTest {

	private final KeyFade fade = new KeyFade();

	@Test
	void aHeldKeyIsFullyLit() {
		assertThat(fade.amount(true, 1000, 200)).isEqualTo(1.0F);
	}

	@Test
	void aKeyNeverPressedIsDark() {
		assertThat(fade.amount(false, 1000, 200)).isZero();
	}

	@Test
	void withoutAFadeAReleasedKeyGoesDarkAtOnce() {
		fade.amount(true, 1000, 0);

		assertThat(fade.amount(false, 1000, 0)).isZero();
	}

	@Test
	void aReleasedKeyFadesOutOverTheFadeTime() {
		fade.amount(true, 1000, 200);

		assertThat(fade.amount(false, 1050, 200)).isEqualTo(0.75F);
		assertThat(fade.amount(false, 1200, 200)).isZero();
		assertThat(fade.amount(false, 5000, 200)).isZero();
	}

	@Test
	void mixingGoesFromOneColourToTheOtherInEveryChannel() {
		assertThat(KeyColors.mix(0x00000000, 0xFF804020, 0.0F)).isZero();
		assertThat(KeyColors.mix(0x00000000, 0xFF804020, 1.0F)).isEqualTo(0xFF804020);
		assertThat(KeyColors.mix(0x00000000, 0xFF804020, 0.5F)).isEqualTo(0x80402010);
	}

	@Test
	void opacityBecomesTheAlphaOfAColour() {
		assertThat(KeyColors.withOpacity(0x123456, 100)).isEqualTo(0xFF123456);
		assertThat(KeyColors.withOpacity(0x123456, 0)).isEqualTo(0x00123456);
	}
}
