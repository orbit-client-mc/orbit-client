package me.hazch.pvpclient.brand;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BrandTest {

	@Test
	void theWindowTitleIsTheNameAndTheGameVersion() {
		assertThat(Brand.windowTitle("1.8.9")).isEqualTo("Orbit client 1.8.9");
	}

	@Test
	void theVersionCornerAddsTheNameAfterADot() {
		assertThat("Minecraft 26.3" + Brand.VERSION_SUFFIX).isEqualTo("Minecraft 26.3 · Orbit client");
	}
}
