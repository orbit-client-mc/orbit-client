package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.gui.screen.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.lwjgl.input.Keyboard;

/**
 * Right Shift (rebindable under Controls → "Orbit client") opens the HUD editor while playing; the module screen is
 * one button away from it.
 */
public final class GuiControls {

	private static final String CATEGORY = "Orbit client";

	private static KeyBinding modulesKey;

	private GuiControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() ->
			modulesKey = KeybindRegistry.register("Módulos", Keyboard.KEY_RSHIFT, CATEGORY));
		MinecraftClientEvents.TICK_END.register(GuiControls::tick);
	}

	/** Name of the bound key, for the module card. */
	static String keyName() {
		return FeatureKeys.name(modulesKey);
	}

	/** The binding, for the module screen to change it; null until the game registers it. */
	static KeyBinding binding() {
		return modulesKey;
	}

	/** The key that also closes the screens it leads to, or -1. */
	private static int keyCode() {
		return modulesKey == null ? -1 : modulesKey.getKeyCode();
	}

	private static void tick(Minecraft minecraft) {
		if (modulesKey == null) {
			return;
		}
		while (modulesKey.consumeClick()) {
			if (minecraft.screen == null) {
				minecraft.openScreen(new HudEditorScreen(null, null, keyCode()));
			}
		}
	}
}
