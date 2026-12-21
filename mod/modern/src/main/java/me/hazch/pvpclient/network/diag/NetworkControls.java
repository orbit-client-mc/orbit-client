package me.hazch.pvpclient.network.diag;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.module.FeatureKeys;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** F8 (rebindable under Controls → "Orbit client"; unused by the game) shows or hides the connection diagnostics. */
public final class NetworkControls {

	/** Saved in {@code options.txt} under this name, and named in the game's language files. */
	private static final String NAME = "key.pvpclient.network.diagnostics";

	private static KeyMapping overlayKey;

	private NetworkControls() {
	}

	public static void install() {
		overlayKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(NAME, InputConstants.KEY_F8, FeatureKeys.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(NetworkControls::tick);
	}

	/** Name of the bound key, for the module card. */
	public static String keyName() {
		return FeatureKeys.name(overlayKey);
	}

	/** The binding, for the module screen to change it; null until the module starts. */
	public static KeyMapping binding() {
		return overlayKey;
	}

	private static void tick(Minecraft minecraft) {
		while (overlayKey.consumeClick()) {
			ClientHud.find(NetOverlay.KEY)
				.ifPresent(element -> ClientHud.setVisible(element, !ClientHud.placement(element).visible()));
		}
		boolean wanted = ClientHud.isEditing() || ClientHud.isVisible(NetOverlay.KEY)
			|| ClientHud.isVisible(PingElement.KEY);
		NetMeasuring.set(wanted);
		PingSampler.tick(wanted ? PingTargets.current(minecraft) : null);
	}
}
