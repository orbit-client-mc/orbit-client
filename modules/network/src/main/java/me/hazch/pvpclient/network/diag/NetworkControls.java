package me.hazch.pvpclient.network.diag;

import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.FeatureKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;

/** F8 (rebindable under Controls → "Orbit client") shows or hides the connection diagnostics. */
public final class NetworkControls {

	private static final String CATEGORY = "Orbit client";
	/** LWJGL key code of F8 (unused by vanilla 1.8.9). */
	private static final int KEY_F8 = 66;

	private static KeyBinding overlayKey;

	private NetworkControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() ->
			overlayKey = KeybindRegistry.register("Diagnóstico de red", KEY_F8, CATEGORY));
		MinecraftClientEvents.TICK_END.register(NetworkControls::tick);
	}

	/** Name of the bound key, for the module card. */
	public static String keyName() {
		return FeatureKeys.name(overlayKey);
	}

	/** The binding, for the module screen to change it; null until the game registers it. */
	public static KeyBinding binding() {
		return overlayKey;
	}

	private static void tick(Minecraft minecraft) {
		if (overlayKey == null) {
			return;
		}
		while (overlayKey.consumeClick()) {
			ClientHud.find(NetOverlay.KEY).ifPresent(element -> ClientHud.setVisible(element, !ClientHud.placement(element).visible()));
		}
		PingSampler.tick(minecraft,
			ClientHud.isEditing() || ClientHud.isVisible(NetOverlay.KEY) || ClientHud.isVisible(PingElement.KEY));
	}
}
