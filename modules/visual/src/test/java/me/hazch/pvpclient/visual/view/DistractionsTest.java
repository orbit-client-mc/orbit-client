package me.hazch.pvpclient.visual.view;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DistractionsTest {

	@Test
	void fullLevelKeepsVanillaFireOffset() {
		assertThat(Distractions.fireOffset(100)).isEqualTo(-0.3F);
	}

	@Test
	void lowerLevelsSinkTheFireFurtherDown() {
		assertThat(Distractions.fireOffset(40)).isLessThan(Distractions.fireOffset(70));
		assertThat(Distractions.fireOffset(0)).isCloseTo(-1.0F, org.assertj.core.api.Assertions.within(0.0001F));
	}
}
