package me.hazch.pvpclient.performance.nametag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LabelTextTest {

	@Test
	void plainAndColouredNamesAreBatched() {
		assertThat(LabelText.canBatch("hazch")).isTrue();
		assertThat(LabelText.canBatch("§a[VIP] §lPlayer§r §k??")).isTrue();
		assertThat(LabelText.canBatch("ends with §")).isTrue();
	}

	@Test
	void underlinedOrStruckNamesKeepTheVanillaPath() {
		assertThat(LabelText.canBatch("§nunder")).isFalse();
		assertThat(LabelText.canBatch("a §Mstrike")).isFalse();
	}
}
