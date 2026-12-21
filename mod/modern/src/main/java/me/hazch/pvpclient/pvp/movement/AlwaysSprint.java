package me.hazch.pvpclient.pvp.movement;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.PvpOptions;

/**
 * The "movementModes" card on 26.3: the movement code sees the sprint key as held all the time, so the game still
 * decides when sprinting may start (forward key, food, item in use, blindness). The key binding itself is never
 * written, so the game's own hold or toggle setting keeps working underneath.
 */
public final class AlwaysSprint {

	private AlwaysSprint() {
	}

	public static boolean isOn() {
		return ClientConfig.get(PvpOptions.MOVEMENT_MODES);
	}

	/** Whether the movement code should see the sprint key as down, given whether the game says it is. */
	public static boolean sprintDown(boolean down) {
		return down || isOn();
	}
}
