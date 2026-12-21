package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.Camera;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.junit.jupiter.api.Test;

/** Loading each game class applies the visual mixins to it, which fails here if a target moved. */
class VisualMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theCrosshairAndTheScreenOverlaysAreHooked() {
		assertThat(methodNames(Hud.class))
				.anyMatch(name -> name.contains("pvpclient$drawTheCustomCrosshair"))
				.anyMatch(name -> name.contains("pvpclient$hideThePumpkin"))
				.anyMatch(name -> name.contains("pvpclient$hideThePortal"));
	}

	@Test
	void theWaterAndFireInFrontOfTheCameraAreHooked() {
		assertThat(methodNames(ScreenEffectRenderer.class))
				.anyMatch(name -> name.contains("pvpclient$hideTheWater"))
				.anyMatch(name -> name.contains("pvpclient$hideTheFire"))
				.anyMatch(name -> name.contains("pvpclient$lowerTheFire"));
	}

	@Test
	void theFogIsHooked() {
		assertThat(methodNames(FogRenderer.class))
				.anyMatch(name -> name.contains("pvpclient$noteTheOpenAir"))
				.anyMatch(name -> name.contains("pvpclient$applyTheFogCard"));
	}

	@Test
	void theCameraTakesTheZoomAndTheFreelookAngles() {
		assertThat(methodNames(Camera.class))
				.anyMatch(name -> name.contains("pvpclient$zoomIn"))
				.anyMatch(name -> name.contains("pvpclient$freelookYaw"))
				.anyMatch(name -> name.contains("pvpclient$freelookPitch"));
	}

	@Test
	void theMouseFeedsTheZoomAndTheFreelook() {
		assertThat(methodNames(MouseHandler.class))
				.anyMatch(name -> name.contains("pvpclient$updateZoomAndFreelook"))
				.anyMatch(name -> name.contains("pvpclient$turnWithZoomAndFreelook"))
				.anyMatch(name -> name.contains("pvpclient$zoomWithTheWheel"));
	}

	@Test
	void yourOwnNameTagIsHookedOutsideTheInventory() {
		assertThat(methodNames(LivingEntityRenderer.class)).anyMatch(name -> name.contains("pvpclient$showYourOwnName"));
		assertThat(methodNames(InventoryScreen.class)).anyMatch(name -> name.contains("pvpclient$withoutYourName"));
	}
}
