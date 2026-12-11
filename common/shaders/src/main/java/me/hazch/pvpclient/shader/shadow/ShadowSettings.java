package me.hazch.pvpclient.shader.shadow;

import me.hazch.pvpclient.shader.program.PackConstants;

/**
 * The size and reach of the shadow map a pack asks for, as this renderer will make it.
 *
 * @param resolution the side of the square map, in texels
 * @param distance   how far the map reaches from the player each way, in blocks
 * @param interval   the size of the grid the map snaps to, in blocks (0 for none)
 */
public record ShadowSettings(int resolution, float distance, float interval) {

	/** The largest map made, whatever the pack asks: 2048 squared is already 16 MB of depth and 8 MB of colour. */
	public static final int MAX_RESOLUTION = 2048;
	/** The smallest, so that a pack with a nonsensical value still gets a map that shows something. */
	public static final int MIN_RESOLUTION = 128;
	/** The farthest the map reaches, whatever the pack asks: past this a texel of it would be many blocks wide. */
	public static final float MAX_DISTANCE = 1024.0F;
	/** The largest grid the map snaps to. */
	public static final float MAX_INTERVAL = 64.0F;

	public ShadowSettings {
		if (resolution < MIN_RESOLUTION || resolution > MAX_RESOLUTION) {
			throw new IllegalArgumentException("A shadow map has " + MIN_RESOLUTION + " to " + MAX_RESOLUTION + " texels a side, not " + resolution);
		}
		if (!(distance > 0.0F) || !Float.isFinite(distance)) {
			throw new IllegalArgumentException("The shadow distance must be positive, not " + distance);
		}
	}

	/** What {@code constants} ask for, with the resolution held between the limits and a distance that makes sense. */
	public static ShadowSettings of(PackConstants constants) {
		int resolution = Math.clamp(constants.shadowMapResolution(), MIN_RESOLUTION, MAX_RESOLUTION);
		float distance = constants.shadowDistance();
		float interval = constants.shadowIntervalSize();
		return new ShadowSettings(resolution,
			distance > 0.0F && Float.isFinite(distance) ? Math.min(distance, MAX_DISTANCE) : PackConstants.DEFAULT_SHADOW_DISTANCE,
			interval > 0.0F && Float.isFinite(interval) ? Math.min(interval, MAX_INTERVAL) : 0.0F);
	}
}
