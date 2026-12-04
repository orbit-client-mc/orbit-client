package me.hazch.pvpclient.visual.view;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;

/** What the screen shows besides the world: damage shake, vignette, overlays. Each can be dialled down. */
public final class Distractions {

	private static final float PERCENT = 100.0F;
	/** Vanilla's offset of the fire overlay, and how far further down it sinks at level 0. */
	private static final float FIRE_BASE = -0.3F;
	private static final float FIRE_SINK = 0.7F;

	private Distractions() {
	}

	private static boolean on() {
		return ClientConfig.get(VisualOptions.DISTRACTIONS);
	}

	/** The roll of the camera when you take damage, scaled to the kept percentage of vanilla's. */
	public static float hurtRoll(float vanilla) {
		return on() ? vanilla * ClientConfig.get(VisualOptions.HURT_SHAKE) / PERCENT : vanilla;
	}

	public static boolean hideVignette() {
		return on() && ClientConfig.get(VisualOptions.HIDE_VIGNETTE);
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
		return on() ? fireOffset(ClientConfig.get(VisualOptions.FIRE_LEVEL)) : vanilla;
	}

	static float fireOffset(int levelPercent) {
		return FIRE_BASE - (1.0F - levelPercent / PERCENT) * FIRE_SINK;
	}
}
