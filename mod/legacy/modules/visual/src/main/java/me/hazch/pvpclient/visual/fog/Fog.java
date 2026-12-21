package me.hazch.pvpclient.visual.fog;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;

/**
 * The fog of the normal world, with the player's distances. Only the branch vanilla uses for open air is
 * changed: water, lava and blindness fog stay as they are. "No fog" pushes the fog out of reach (and also
 * removes the thick fog of the Nether), which shows terrain up to the render distance: an advantage.
 */
public final class Fog {

	private Fog() {
	}

	/** Start of the open-air fog; vanilla uses 75 % of the render distance. */
	public static float start(float vanilla, float renderDistance) {
		if (!ClientConfig.get(VisualOptions.FOG)) {
			return vanilla;
		}
		return FogDistances.start(renderDistance, ClientConfig.get(VisualOptions.FOG_NONE),
			ClientConfig.get(VisualOptions.FOG_START));
	}

	/** End of the open-air fog; vanilla uses the render distance. */
	public static float end(float vanilla, float renderDistance) {
		if (!ClientConfig.get(VisualOptions.FOG)) {
			return vanilla;
		}
		return FogDistances.end(renderDistance, ClientConfig.get(VisualOptions.FOG_NONE),
			ClientConfig.get(VisualOptions.FOG_START), ClientConfig.get(VisualOptions.FOG_END));
	}

	/** The Nether's thick fog: only "no fog" changes it. {@code isEnd} tells the end distance from the start. */
	public static float thick(float vanilla, boolean isEnd) {
		if (!ClientConfig.get(VisualOptions.FOG) || !ClientConfig.get(VisualOptions.FOG_NONE)) {
			return vanilla;
		}
		return isEnd ? FogDistances.FAR * 2 : FogDistances.FAR;
	}
}
