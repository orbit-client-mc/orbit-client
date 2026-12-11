package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextBlendTest {

	@Test
	void textTheGameDrewSolidStaysSolidWithBlendingOn() {
		// The scoreboard's colour, 0x20FFFFFF: unblended it shows as opaque, blended as it is it would barely show.
		assertThat(TextBlend.opaque(0x20 / 255.0F)).isEqualTo(1.0F);
	}

	@Test
	void textTheAlphaTestHidStaysHidden() {
		assertThat(TextBlend.opaque(0.05F)).isEqualTo(0.05F);
	}
}
