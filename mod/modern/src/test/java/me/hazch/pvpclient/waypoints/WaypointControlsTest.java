package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.junit.jupiter.api.Test;

class WaypointControlsTest {

	/** A key no binding of the game or the client uses. */
	private static final int FREE_KEY = InputConstants.KEY_F24;

	@Test
	void pressesMadeWhileOffAreDroppedInsteadOfKeptForLater() {
		KeyMapping binding = new KeyMapping("key.pvpclient.test.drain", FREE_KEY, KeyMapping.Category.MISC);
		InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(FREE_KEY);
		KeyMapping.click(key);
		KeyMapping.click(key);
		KeyMapping.click(key);
		assertThat(binding.consumeClick()).isTrue();

		WaypointControls.drainClicks(binding);

		assertThat(binding.consumeClick()).isFalse();
	}
}
