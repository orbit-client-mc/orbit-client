package me.hazch.pvpclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.gui.screen.HudEditorScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Right Shift (rebindable under Controls → "Orbit client") opens the HUD editor while playing; the module screen is
 * one button away from it.
 */
public final class GuiControls {

	private static final String MENU_KEY = "key.pvpclient.menu";

	private static final ReopenGuard REOPEN_GUARD = new ReopenGuard();

	private static KeyMapping modulesKey;

	private GuiControls() {
	}

	public static void install() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvpclient", "orbit"));
		modulesKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(MENU_KEY, InputConstants.KEY_RSHIFT, category));
		ClientTickEvents.END_CLIENT_TICK.register(GuiControls::tick);
	}

	/** Name of the bound key, for the module card. */
	static String keyName() {
		return FeatureKeys.name(modulesKey);
	}

	/** The binding, for the module screen to change it; null until the module starts. */
	static KeyMapping binding() {
		return modulesKey;
	}

	/** For a screen that the menu key is closing: holding the key must not open the menu again. */
	public static void closedByMenuKey() {
		REOPEN_GUARD.closedByKey();
	}

	/** The keyboard key that also closes the screens it leads to, or -1. */
	private static int keyCode() {
		InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(modulesKey);
		return bound.getType() == InputConstants.Type.KEYSYM ? bound.getValue() : -1;
	}

	private static void tick(Minecraft minecraft) {
		int key = keyCode();
		boolean mayOpen = REOPEN_GUARD.mayOpen(key >= 0 && InputConstants.isKeyDown(minecraft.getWindow(), key));
		while (modulesKey.consumeClick()) {
			if (mayOpen && minecraft.screen == null) {
				minecraft.setScreen(new HudEditorScreen(null, null, keyCode()));
			}
		}
	}
}
