package me.hazch.pvpclient.waypoints;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.module.FeatureKeys;
import me.hazch.pvpclient.gui.ReopenGuard;
import me.hazch.pvpclient.waypoints.screen.WaypointsScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The waypoint keys: add one here, open the list, and switch profile (unbound until the player sets it). */
final class WaypointControls {

	private static final String ADD_KEY = "key.pvpclient.waypoints.add";
	private static final String LIST_KEY = "key.pvpclient.waypoints.list";
	private static final String PROFILE_KEY = "key.pvpclient.waypoints.nextProfile";

	/** Held after it closes the list, the key repeats, and with no screen open each repeat would open it again. */
	private static final ReopenGuard REOPEN_GUARD = new ReopenGuard();

	private static KeyMapping addKey;
	private static KeyMapping listKey;
	private static KeyMapping profileKey;

	private WaypointControls() {
	}

	/** B and N, as on 1.8.9: free in vanilla 26.3 and in the rest of the client. */
	static void install() {
		addKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(ADD_KEY, InputConstants.KEY_B, FeatureKeys.CATEGORY));
		listKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(LIST_KEY, InputConstants.KEY_N, FeatureKeys.CATEGORY));
		profileKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(PROFILE_KEY, InputConstants.UNKNOWN.getValue(),
			FeatureKeys.CATEGORY));
		ClientTickEvents.END_CLIENT_TICK.register(WaypointControls::tick);
	}

	/** The bindings, for the module screen to change them; null until the module starts. */
	static KeyMapping addBinding() {
		return addKey;
	}

	static KeyMapping listBinding() {
		return listKey;
	}

	static KeyMapping profileBinding() {
		return profileKey;
	}

	private static void tick(Minecraft minecraft) {
		// Lets go of the level once the player leaves it, instead of at the next join.
		WaypointSession.context(minecraft);
		if (!ClientConfig.get(WaypointOptions.ENABLED)) {
			// Otherwise presses made while off would all act at once when the card is turned on.
			drainClicks(addKey, listKey, profileKey);
			return;
		}
		while (addKey.consumeClick()) {
			if (minecraft.gui.screen() == null) {
				tell(minecraft, WaypointSession.addHere(minecraft));
			}
		}
		int listCode = keyboardCode(listKey);
		boolean mayOpenList = REOPEN_GUARD.mayOpen(listCode >= 0 && InputConstants.isKeyDown(listCode));
		while (listKey.consumeClick()) {
			if (mayOpenList && minecraft.gui.screen() == null) {
				minecraft.gui.setScreen(new WaypointsScreen(listCode, REOPEN_GUARD::closedByKey));
			}
		}
		while (profileKey.consumeClick()) {
			if (minecraft.gui.screen() == null && WaypointSession.context(minecraft).isPresent()) {
				WaypointBook next = WaypointSession.book(minecraft).cycle(1);
				WaypointSession.update(minecraft, next);
				tell(minecraft, WaypointsTexts.ACTIVE_PROFILE.format(next.active()));
			}
		}
	}

	static void drainClicks(KeyMapping... bindings) {
		for (KeyMapping binding : bindings) {
			while (binding.consumeClick()) {
				// Dropped on purpose.
			}
		}
	}

	/** The keyboard key of a binding, which also closes the screen it opens, or -1. */
	private static int keyboardCode(KeyMapping binding) {
		InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(binding);
		return bound.getType() == InputConstants.Type.KEYBOARD ? bound.getValue() : -1;
	}

	/** A line in the chat that only the player sees. */
	private static void tell(Minecraft minecraft, String message) {
		minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("§7[Waypoints] §f" + message));
	}
}
