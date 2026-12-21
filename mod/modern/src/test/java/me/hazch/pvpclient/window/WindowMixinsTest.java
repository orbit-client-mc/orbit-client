package me.hazch.pvpclient.window;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.Test;

/** Loading the game's main class applies the window mixin, which fails here if a target moved. */
class WindowMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theWindowOpensAndClosesAsRemembered() {
		assertThat(methodNames(Minecraft.class))
			.anyMatch(name -> name.contains("pvpclient$lastWindowSize"))
			.anyMatch(name -> name.contains("pvpclient$lastWindowMaximized"))
			.anyMatch(name -> name.contains("pvpclient$rememberWindow"));
	}

	@Test
	void hasNoCardsOfItsOwn() {
		assertThat(new WindowModule().features()).isEmpty();
		assertThat(new WindowModule().options()).isEmpty();
	}
}
