package me.hazch.pvpclient.network.diag;

import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.lang.KeyNames;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.network.LegacyNetworkTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;

/** F8 (rebindable under Controls → "Orbit client") shows or hides the connection diagnostics. */
public final class NetworkControls {

	/** LWJGL key code of F8 (unused by vanilla 1.8.9). */
	private static final int KEY_F8 = 66;

	private static KeyBinding overlayKey;

	private NetworkControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() ->
			overlayKey = KeybindRegistry.register(
				KeyNames.register("Diagnóstico de red", LegacyNetworkTexts.KEY_DIAGNOSTICS), KEY_F8, KeyNames.CATEGORY));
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
		boolean wanted = ClientHud.isEditing() || ClientHud.isVisible(NetOverlay.KEY)
			|| ClientHud.isVisible(PingElement.KEY);
		PingSampler.tick(wanted ? PingTargets.current(minecraft) : null);
	}
}
