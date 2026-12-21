package me.hazch.pvpclient.visual.view;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FireLevelTest {

	@Test
	void fullLevelKeepsVanillaFireOffset() {
		assertThat(FireLevel.offset(100)).isEqualTo(FireLevel.VANILLA_OFFSET);
	}

	@Test
	void lowerLevelsSinkTheFireFurtherDown() {
		assertThat(FireLevel.offset(40)).isLessThan(FireLevel.offset(70));
		assertThat(FireLevel.offset(0)).isCloseTo(-1.0F, within(0.0001F));
	}
}
