package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.gui.font.FontManager;
import org.junit.jupiter.api.Test;

/** Loading the font manager applies the font mixin to it, which fails here if a target moved. */
class FontMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void everyFontReloadHearsOfTheCustomFont() {
		assertThat(methodNames(FontManager.class))
			.anyMatch(name -> name.contains("pvpclient$chooseTheCustomFont"))
			.anyMatch(name -> name.contains("pvpclient$addTheCustomFont"));
	}
}
