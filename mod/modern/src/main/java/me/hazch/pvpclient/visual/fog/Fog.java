package me.hazch.pvpclient.visual.fog;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;
import net.minecraft.client.renderer.fog.FogData;

/**
 * The fog of the open air, with the player's distances. The game mixes two fogs and keeps the thicker: one at the
 * edge of the render distance, which the player's distances replace, and one of the place (the Nether's, rain, a
 * boss), which only "no fog" removes. Water, lava, powder snow, blindness and darkness keep the game's: this is only
 * called for the open air. "No fog" shows terrain up to the render distance: an advantage.
 */
public final class Fog {

	private Fog() {
	}

	/** Changes the fog the game set up for the open air; {@code renderDistance} in blocks. */
	public static void applyToOpenAir(FogData fog, float renderDistance) {
		if (!ClientConfig.get(VisualOptions.FOG)) {
			return;
		}
		boolean none = ClientConfig.get(VisualOptions.FOG_NONE);
		int startPercent = ClientConfig.get(VisualOptions.FOG_START);
		fog.renderDistanceStart = FogDistances.start(renderDistance, none, startPercent);
		fog.renderDistanceEnd = FogDistances.end(renderDistance, none, startPercent, ClientConfig.get(VisualOptions.FOG_END));
		if (none) {
			fog.environmentalStart = FogDistances.FAR;
			fog.environmentalEnd = FogDistances.FAR * 2;
		}
	}
}
