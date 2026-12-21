package me.hazch.pvpclient.cosmetics;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.module.FeatureKeys;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/**
 * The key that opens the cape editor, unbound until the player sets it: the editor is also behind a button of the
 * game's skin options.
 */
final class CapeControls {

	private static final String EDIT_KEY = "key.pvpclient.editCape";

	private static KeyMapping editKey;

	private CapeControls() {
	}

	static void install() {
		editKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping(EDIT_KEY, InputConstants.UNKNOWN.getValue(), FeatureKeys.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			while (editKey.consumeClick()) {
				if (minecraft.gui.screen() == null) {
					CapeFeature.openEditor(null);
				}
			}
		});
	}

	/** The binding, for the module screen to change it; null until the module starts. */
	static KeyMapping editBinding() {
		return editKey;
	}
}
