package me.hazch.pvpclient.window;

import me.hazch.pvpclient.core.module.ClientModule;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The game window: it opens as it was last closed (see {@link WindowMemory}). The borderless window of 1.8.9 is left
 * out: with "Exclusive fullscreen" off (the default), the game's own fullscreen is already a frameless window over
 * the whole monitor, and a second one would change the window size the game keeps for leaving fullscreen.
 */
public final class WindowModule implements ClientModule {

	@Override
	public String id() {
		return "window";
	}

	@Override
	public void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> WindowMemory.look(minecraft.getWindow()));
	}
}
