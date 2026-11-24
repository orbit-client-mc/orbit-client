package me.hazch.pvpclient.gui;

import me.hazch.pvpclient.gui.screen.ModulesScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.lwjgl.input.Keyboard;

/** Right Shift (rebindable under Controls → "PvPClient") opens the module screen while playing. */
public final class GuiControls {

	private static final String CATEGORY = "PvPClient";

	private static KeyBinding modulesKey;

	private GuiControls() {
	}

	public static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() ->
			modulesKey = KeybindRegistry.register("Módulos", Keyboard.KEY_RSHIFT, CATEGORY));
		MinecraftClientEvents.TICK_END.register(GuiControls::tick);
	}

	/** Opens the module screen over {@code parent} (null while playing). */
	public static void openModules(Minecraft minecraft, Screen parent) {
		minecraft.openScreen(new ModulesScreen(parent, modulesKey == null ? -1 : modulesKey.getKeyCode()));
	}

	private static void tick(Minecraft minecraft) {
		if (modulesKey == null) {
			return;
		}
		while (modulesKey.consumeClick()) {
			if (minecraft.screen == null) {
				openModules(minecraft, null);
			}
		}
	}
}
