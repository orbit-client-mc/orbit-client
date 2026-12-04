package me.hazch.pvpclient.visual.fog;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;

/**
 * The fog of the normal world, with the player's distances. Only the branch vanilla uses for open air is
 * changed: water, lava and blindness fog stay as they are. "No fog" pushes the fog out of reach (and also
 * removes the thick fog of the Nether), which shows terrain up to the render distance: an advantage.
 */
public final class Fog {

	/** Far beyond any render distance, so the fog factor stays at zero. */
	static final float FAR = 1.0E6F;
	/** Fog must end after it starts, or the linear fog factor divides by zero. */
	private static final float MIN_LENGTH = 1.0F;
	private static final float PERCENT = 100.0F;

	private Fog() {
	}

	/** Start of the open-air fog; vanilla uses 75 % of the render distance. */
	public static float start(float vanilla, float renderDistance) {
		if (!ClientConfig.get(VisualOptions.FOG)) {
			return vanilla;
		}
		return start(renderDistance, ClientConfig.get(VisualOptions.FOG_NONE), ClientConfig.get(VisualOptions.FOG_START));
	}

	/** End of the open-air fog; vanilla uses the render distance. */
	public static float end(float vanilla, float renderDistance) {
		if (!ClientConfig.get(VisualOptions.FOG)) {
			return vanilla;
		}
		return end(renderDistance, ClientConfig.get(VisualOptions.FOG_NONE), ClientConfig.get(VisualOptions.FOG_START),
			ClientConfig.get(VisualOptions.FOG_END));
	}

	/** The Nether's thick fog: only "no fog" changes it. {@code isEnd} tells the end distance from the start. */
	public static float thick(float vanilla, boolean isEnd) {
		if (!ClientConfig.get(VisualOptions.FOG) || !ClientConfig.get(VisualOptions.FOG_NONE)) {
			return vanilla;
		}
		return isEnd ? FAR * 2 : FAR;
	}

	static float start(float renderDistance, boolean none, int startPercent) {
		return none ? FAR : renderDistance * startPercent / PERCENT;
	}

	static float end(float renderDistance, boolean none, int startPercent, int endPercent) {
		if (none) {
			return FAR * 2;
		}
		return Math.max(start(renderDistance, false, startPercent) + MIN_LENGTH, renderDistance * endPercent / PERCENT);
	}
}
