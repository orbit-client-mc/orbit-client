package me.hazch.pvpclient.visual.view;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import me.hazch.pvpclient.visual.VisualOptions;

/** What the screen shows besides the world: damage shake, vignette, overlays. Each can be dialled down. */
public final class Distractions {

	private static final float PERCENT = 100.0F;

	private Distractions() {
	}

	private static boolean on() {
		return ClientConfig.get(VisualOptions.DISTRACTIONS);
	}

	/** The roll of the camera when you take damage, scaled to the kept percentage of vanilla's. */
	public static float hurtRoll(float vanilla) {
		return on() ? vanilla * ClientConfig.get(LegacyVisualOptions.HURT_SHAKE) / PERCENT : vanilla;
	}

	public static boolean hideVignette() {
		return on() && ClientConfig.get(LegacyVisualOptions.HIDE_VIGNETTE);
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

	/** Vertical offset of the fire overlay: vanilla's at level 100, sunk further down at lower levels. */
	public static float fireOffset(float vanilla) {
		return on() ? FireLevel.offset(ClientConfig.get(VisualOptions.FIRE_LEVEL)) : vanilla;
	}
}
