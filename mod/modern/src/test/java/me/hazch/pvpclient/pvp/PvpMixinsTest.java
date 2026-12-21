package me.hazch.pvpclient.pvp;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

/** Loading the game classes applies the PvP mixins, which fails here if a target moved. */
class PvpMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theCameraTurnReadsThePreciseSensitivity() {
		assertThat(methodNames(MouseHandler.class))
			.anyMatch(name -> name.contains("pvpclient$preciseSensitivity"))
			.anyMatch(name -> name.contains("pvpclient$verticalSensitivity"));
	}

	@Test
	void theKeyboardInputCanAlwaysSprint() {
		assertThat(methodNames(KeyboardInput.class)).anyMatch(name -> name.contains("pvpclient$alwaysSprint"));
	}

	@Test
	void bothFlightSpeedsAreHooked() {
		assertThat(methodNames(Player.class)).anyMatch(name -> name.contains("pvpclient$flySpeed"));
		assertThat(methodNames(LocalPlayer.class)).anyMatch(name -> name.contains("pvpclient$verticalFlySpeed"));
	}
}
