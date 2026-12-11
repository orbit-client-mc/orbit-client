package me.hazch.pvpclient.tab;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TabPingTest {

	@Test
	void hidesAPingBelowTheThreshold() {
		assertThat(TabPing.isHidden(49, 50)).isTrue();
	}

	@Test
	void showsAPingAtTheThreshold() {
		assertThat(TabPing.isHidden(50, 50)).isFalse();
	}

	@Test
	void thresholdZeroHidesNothing() {
		assertThat(TabPing.isHidden(0, 0)).isFalse();
	}

	@Test
	void anUnknownPingIsNeverHidden() {
		assertThat(TabPing.isHidden(-1, 50)).isFalse();
	}

	@Test
	void writesTheNumber() {
		assertThat(TabPing.label(87)).isEqualTo("87");
	}

	@Test
	void capsHugePings() {
		assertThat(TabPing.label(12_000)).isEqualTo("999+");
	}

	@Test
	void writesAQuestionMarkForAnUnknownPing() {
		assertThat(TabPing.label(-1)).isEqualTo("?");
	}

	@Test
	void coloursByBand() {
		assertThat(TabPing.color(40)).isEqualTo(TabPing.GOOD);
		assertThat(TabPing.color(120)).isEqualTo(TabPing.FAIR);
		assertThat(TabPing.color(250)).isEqualTo(TabPing.POOR);
		assertThat(TabPing.color(900)).isEqualTo(TabPing.BAD);
		assertThat(TabPing.color(-1)).isEqualTo(TabPing.BAD);
	}
}
