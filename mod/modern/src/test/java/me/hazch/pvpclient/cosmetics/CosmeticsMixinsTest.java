package me.hazch.pvpclient.cosmetics;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.junit.jupiter.api.Test;

/** Loading the game classes applies the cosmetics mixins, which fails here if a target moved. */
class CosmeticsMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theNameTagGetsItsBadge() {
		assertThat(methodNames(EntityRenderer.class)).anyMatch(name -> name.contains("pvpclient$badgeOnName"));
	}

	@Test
	void thePlayerListGetsItsBadge() {
		assertThat(methodNames(PlayerTabOverlay.class)).anyMatch(name -> name.contains("pvpclient$badgeOnRow"));
	}

	@Test
	void theCapeLayerCanDrawTheCustomCape() {
		assertThat(methodNames(CapeLayer.class))
			.anyMatch(name -> name.contains("pvpclient$aCustomCapeCountsAsOne"))
			.anyMatch(name -> name.contains("pvpclient$drawCustomCape"));
	}

	@Test
	void theSkinOptionsOpenTheEditor() {
		assertThat(methodNames(SkinCustomizationScreen.class)).anyMatch(name -> name.contains("pvpclient$addCapeButton"));
	}
}
