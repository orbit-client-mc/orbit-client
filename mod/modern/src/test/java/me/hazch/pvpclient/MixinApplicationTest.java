package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Stream;
import me.hazch.pvpclient.probe.BareStandState;
import me.hazch.pvpclient.probe.BaseEntityRendering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import org.junit.jupiter.api.Test;

/**
 * Runs under fabric-loader-junit, so loading a game class applies the mixins to it. A target that no
 * longer exists, or fewer name draw calls than required, fails here and not when the game starts.
 */
class MixinApplicationTest {
	private static Stream<String> methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName);
	}

	@Test
	void theNameTagRendererIsHooked() {
		assertThat(methodNames(SubmitNodeCollection.class)).anyMatch(name -> name.contains("pvpclient$tagName"));
		assertThat(methodNames(TextFeatureRenderer.class))
				.anyMatch(name -> name.contains("pvpclient$prepareName"))
				.anyMatch(name -> name.contains("pvpclient$beginPass"))
				.anyMatch(name -> name.contains("pvpclient$endPass"));
	}

	@Test
	void theMeterCanLeaveTheHudOut() {
		assertThat(methodNames(Hud.class)).anyMatch(name -> name.contains("pvpclient$skipForTheMeter"));
	}

	@Test
	void armorStandsHaveTheirShortPath() {
		assertThat(methodNames(ArmorStandRenderer.class))
				.anyMatch(name -> name.contains("pvpclient$extractBareStand"))
				.anyMatch(name -> name.contains("pvpclient$submitBareStand"));
		assertThat(BaseEntityRendering.class).isAssignableFrom(ArmorStandRenderer.class);
		assertThat(BareStandState.class).isAssignableFrom(ArmorStandRenderState.class);
	}

	@Test
	void theMeterHearsAboutEveryFrame() {
		assertThat(methodNames(Minecraft.class)).anyMatch(name -> name.contains("pvpclient$frameEnd"));
	}

	@Test
	void fontReloadsDropTheCache() {
		assertThat(methodNames(FontManager.class)).anyMatch(name -> name.contains("pvpclient$dropCachedText"));
	}
}
