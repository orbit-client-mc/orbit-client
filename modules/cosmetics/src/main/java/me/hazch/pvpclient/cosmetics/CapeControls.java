package me.hazch.pvpclient.cosmetics;

import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;

/**
 * The key that opens the cape editor, unbound until the player sets it: the editor is also behind a button of the
 * game's skin options.
 */
final class CapeControls {

	private static final String CATEGORY = "Orbit client";
	private static final int KEY_NONE = 0;

	private static KeyBinding editKey;

	private CapeControls() {
	}

	static void install(CapeFeature feature) {
		KeybindEvents.REGISTER_KEYBINDS.register(
			() -> editKey = KeybindRegistry.register("Editar capa", KEY_NONE, CATEGORY));
		MinecraftClientEvents.TICK_END.register(minecraft -> {
			while (editKey != null && editKey.consumeClick()) {
				if (minecraft.screen == null) {
					CapeFeature.openEditor(null);
				}
			}
		});
	}

	/** The binding, for the module screen to change it; null until the game registers it. */
	static KeyBinding editBinding() {
		return editKey;
	}
}
