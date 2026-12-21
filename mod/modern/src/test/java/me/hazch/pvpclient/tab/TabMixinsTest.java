package me.hazch.pvpclient.tab;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.junit.jupiter.api.Test;

/** Loading the player list applies its mixin, which fails here if a target moved. */
class TabMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void thePlayerListIsHooked() {
		assertThat(methodNames(PlayerTabOverlay.class))
			.anyMatch(name -> name.contains("pvpclient$ping"))
			.anyMatch(name -> name.contains("pvpclient$pingRoom"))
			.anyMatch(name -> name.contains("pvpclient$heads"))
			.anyMatch(name -> name.contains("pvpclient$header"))
			.anyMatch(name -> name.contains("pvpclient$footer"));
	}
}
