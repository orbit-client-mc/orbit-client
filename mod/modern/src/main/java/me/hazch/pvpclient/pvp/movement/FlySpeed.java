package me.hazch.pvpclient.pvp.movement;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.PvpOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;

/**
 * The chosen flight speed, in creative and spectator only, so that flight a server grants in other modes stays as
 * it sent it. The player's abilities are never written: the movement code reads a scaled value, so the speed the
 * server or the spectator wheel sets stays the base and is what goes back to the server ({@link FlySpeedScale}).
 */
public final class FlySpeed {

	private FlySpeed() {
	}

	/** The speed to fly at, given the one the player's abilities hold. Client thread only. */
	public static float read(float base) {
		return FlySpeedScale.scaled(base, ClientConfig.get(PvpOptions.FLY_SPEED), isCreativeOrSpectator(),
			ClientConfig.get(PvpOptions.FLY_SPEED_PERCENT));
	}

	private static boolean isCreativeOrSpectator() {
		MultiPlayerGameMode gameMode = Minecraft.getInstance().gameMode;
		return gameMode != null && (gameMode.getPlayerMode().isCreative() || gameMode.isSpectator());
	}
}
