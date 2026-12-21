package me.hazch.pvpclient.visual.text;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;

/**
 * Name tags and holograms keep one size in the world, so far away they shrink until they cannot be read. Past a
 * start distance they grow in proportion to the distance (which keeps their size on screen roughly constant), up
 * to a ceiling that stops stacked hologram lines from piling onto each other.
 */
public final class LabelZoom {

	private static final float PERCENT = 100.0F;

	private LabelZoom() {
	}

	/**
	 * @param distance blocks from the camera
	 * @param startDistance below this the label has its vanilla size
	 * @param maxPercent ceiling of the growth, in percent of the vanilla size
	 */
	public static float factor(double distance, int startDistance, int maxPercent) {
		if (startDistance < 1 || distance <= startDistance) {
			return 1.0F;
		}
		float ceiling = Math.max(1.0F, maxPercent / PERCENT);
		return Math.min(ceiling, (float) (distance / startDistance));
	}

	/** The factor with the player's settings; 1 while the feature is off. */
	public static float configured(double distance) {
		if (!ClientConfig.get(LegacyVisualOptions.LEGIBLE_LABELS)) {
			return 1.0F;
		}
		return factor(distance, ClientConfig.get(LegacyVisualOptions.LABEL_START), ClientConfig.get(LegacyVisualOptions.LABEL_MAX));
	}
}
