package me.hazch.pvpclient.pvp.movement;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.PvpOptions;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;

/**
 * The chosen flight speed, in creative and spectator only, so that flight a server grants in other modes stays as
 * it sent it. The player's abilities are never written: the movement code reads a scaled value, so the speed the
 * server or the spectator wheel sets stays the base and is what goes back to the server.
 */
public final class FlySpeed {

	/**
	 * A boost never goes past this (8 times vanilla): sprint-flying much faster moves more blocks in a tick than
	 * a vanilla server accepts, and it pulls the player back.
	 */
	static final float MAX_BOOSTED = 0.4F;

	private static final float PERCENT = 100.0F;

	private FlySpeed() {
	}

	/** The speed to fly at, given the one the player's abilities hold. Client thread only. */
	public static float read(float base) {
		return scaled(base, ClientConfig.get(PvpOptions.FLY_SPEED), isCreativeOrSpectator(),
			ClientConfig.get(PvpOptions.FLY_SPEED_PERCENT));
	}

	static float scaled(float base, boolean enabled, boolean creativeOrSpectator, int percent) {
		if (!enabled || !creativeOrSpectator) {
			return base;
		}
		// A base already over the limit (a server's own fly speed) is kept, not cut down.
		return Math.min(base * (percent / PERCENT), Math.max(base, MAX_BOOSTED));
	}

	private static boolean isCreativeOrSpectator() {
		ClientPlayerInteractionManager manager = Minecraft.getInstance().interactionManager;
		return manager != null && (manager.getGameMode().isCreative() || manager.isSpectator());
	}
}
