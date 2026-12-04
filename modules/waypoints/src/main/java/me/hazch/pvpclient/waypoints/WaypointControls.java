package me.hazch.pvpclient.waypoints;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.waypoints.screen.WaypointsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.text.LiteralText;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;

/** The waypoint keys: add one here, open the list, and switch profile (unbound until the player sets it). */
final class WaypointControls {

	private static final String CATEGORY = "Orbit client";
	/** LWJGL key codes, free in vanilla 1.8.9 and in the rest of the client. */
	private static final int KEY_NONE = 0;
	private static final int KEY_B = 48;
	private static final int KEY_N = 49;

	private static KeyBinding addKey;
	private static KeyBinding listKey;
	private static KeyBinding profileKey;

	private WaypointControls() {
	}

	static void install() {
		KeybindEvents.REGISTER_KEYBINDS.register(() -> {
			addKey = KeybindRegistry.register("Añadir waypoint", KEY_B, CATEGORY);
			listKey = KeybindRegistry.register("Waypoints", KEY_N, CATEGORY);
			profileKey = KeybindRegistry.register("Siguiente perfil de waypoints", KEY_NONE, CATEGORY);
		});
		MinecraftClientEvents.TICK_END.register(WaypointControls::tick);
	}

	/** The bindings, for the module screen to change them; null until the game registers them. */
	static KeyBinding addBinding() {
		return addKey;
	}

	static KeyBinding listBinding() {
		return listKey;
	}

	static KeyBinding profileBinding() {
		return profileKey;
	}

	private static void tick(Minecraft minecraft) {
		if (addKey == null || !ClientConfig.get(WaypointOptions.ENABLED)) {
			return;
		}
		while (addKey.consumeClick()) {
			if (minecraft.screen == null) {
				tell(minecraft, WaypointSession.addHere(minecraft));
			}
		}
		while (listKey.consumeClick()) {
			if (minecraft.screen == null) {
				minecraft.openScreen(new WaypointsScreen(listKey.getKeyCode()));
			}
		}
		while (profileKey.consumeClick()) {
			if (minecraft.screen == null && WaypointSession.context(minecraft).isPresent()) {
				WaypointBook next = WaypointSession.book(minecraft).cycle(1);
				WaypointSession.update(minecraft, next);
				tell(minecraft, "Perfil de waypoints: " + next.active());
			}
		}
	}

	/** A line in the chat that only the player sees. */
	private static void tell(Minecraft minecraft, String message) {
		if (minecraft.gui != null) {
			minecraft.gui.getChat().addMessage(new LiteralText("§7[Waypoints] §f" + message));
		}
	}
}
