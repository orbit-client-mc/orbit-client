package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.junit.jupiter.api.Test;

/** Loading the two game classes applies their mixins, which fails here if a target moved. */
class TooltipMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theTooltipDrawingIsHooked() {
		assertThat(methodNames(GuiGraphicsExtractor.class))
				.anyMatch(name -> name.contains("pvpclient$keepTheTopOnScreen"))
				.anyMatch(name -> name.contains("pvpclient$drawScrollBar"));
	}

	@Test
	void theContainerScreenIsHooked() {
		assertThat(methodNames(AbstractContainerScreen.class))
				.anyMatch(name -> name.contains("pvpclient$noteTheHoveredItem"))
				.anyMatch(name -> name.contains("pvpclient$scrollTheTooltip"));
	}
}
