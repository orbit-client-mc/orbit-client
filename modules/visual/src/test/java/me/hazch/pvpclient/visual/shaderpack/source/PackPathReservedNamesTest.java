package me.hazch.pvpclient.visual.shaderpack.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PackPathReservedNamesTest {

	@Test
	void superscriptDeviceNamesAreRefusedLikeTheOrdinaryOnes() {
		assertThat(PackPath.normalize("shaders/com¹.glsl")).isEmpty();
		assertThat(PackPath.normalize("shaders/LPT²")).isEmpty();
		assertThat(PackPath.normalize("shaders/com³.txt")).isEmpty();
		assertThat(PackPath.normalize("shaders/com1.glsl")).isEmpty();
	}

	@Test
	void similarLookingOrdinaryNamesAreFine() {
		assertThat(PackPath.normalize("shaders/common.glsl")).hasValue("shaders/common.glsl");
		assertThat(PackPath.normalize("shaders/com10.glsl")).hasValue("shaders/com10.glsl");
	}
}
