package me.hazch.pvpclient.visual.view;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;

/**
 * What covers the screen besides the world: the water veil, the portal, a worn pumpkin and the fire. Each can be
 * taken away or dialled down. The damage tilt and the vignette are the game's own options on 26.x.
 */
public final class Distractions {

	private Distractions() {
	}

	private static boolean on() {
		return ClientConfig.get(VisualOptions.DISTRACTIONS);
	}

	public static boolean hideWaterOverlay() {
		return on() && ClientConfig.get(VisualOptions.HIDE_WATER_OVERLAY);
	}

	public static boolean hidePortalOverlay() {
		return on() && ClientConfig.get(VisualOptions.HIDE_PORTAL_OVERLAY);
	}

	public static boolean hidePumpkin() {
		return on() && ClientConfig.get(VisualOptions.HIDE_PUMPKIN);
	}

	/** Whether the fire overlay is drawn at all. */
	public static boolean showFire() {
		return !on() || ClientConfig.get(VisualOptions.FIRE_LEVEL) > 0;
	}

	/** How much further down than vanilla the fire overlay goes; 0 while the card is off. */
	public static float fireDrop() {
		return on() ? FireLevel.offset(ClientConfig.get(VisualOptions.FIRE_LEVEL)) - FireLevel.VANILLA_OFFSET : 0.0F;
	}
}
