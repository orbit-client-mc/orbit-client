package me.hazch.pvpclient.brand;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.TitleScreen;
import org.junit.jupiter.api.Test;

/** Loading the hooked game classes applies the brand mixins, which fails here if a target moved. */
class BrandMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theWindowHasTheOrbitTitleAndIcon() {
		assertThat(methodNames(Minecraft.class))
			.anyMatch(name -> name.contains("pvpclient$titleName"))
			.anyMatch(name -> name.contains("pvpclient$noModdedMark"))
			.anyMatch(name -> name.contains("pvpclient$windowIcon"));
	}

	@Test
	void theTitleScreenNamesTheClient() {
		assertThat(methodNames(TitleScreen.class)).anyMatch(name -> name.contains("pvpclient$brandVersionLine"));
	}

	@Test
	void theLoadingScreenShowsTheBadge() {
		assertThat(methodNames(LoadingOverlay.class))
			.anyMatch(name -> name.contains("pvpclient$registerBadge"))
			.anyMatch(name -> name.contains("pvpclient$badgeUnderLogo"));
	}

	@Test
	void theIconsAndTheBadgeAreInTheJar() {
		for (int size : WindowIcon.SIZES) {
			assertThat(WindowIcon.class.getResource(WindowIcon.path(size))).as("%d px icon", size).isNotNull();
		}
		assertThat(BrandMixinsTest.class.getResource("/assets/pvpclient-brand/textures/title_badge.png")).isNotNull();
	}
}
