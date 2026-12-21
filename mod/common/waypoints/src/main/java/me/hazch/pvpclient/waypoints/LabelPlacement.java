package me.hazch.pvpclient.waypoints;

/**
 * Where and how big to draw a label, from the offset of its place to the player's eyes. A place beyond
 * {@code maxDistance} is drawn closer on the same line of sight, so the far clipping plane does not cut it off;
 * the scale follows the drawn distance, so the label looks the same size at any range.
 *
 * @param distance the real distance, for the text
 */
public record LabelPlacement(double x, double y, double z, float scale, double distance) {

	/** Blocks per text pixel for each block of distance: a name tag seen from ten blocks. */
	private static final double SCALE_PER_BLOCK = 0.002667;
	/** Closer than this the label stops shrinking in the world, so it grows on screen like any name tag. */
	private static final double MIN_SCALE_DISTANCE = 8.0;

	public static LabelPlacement of(double dx, double dy, double dz, double maxDistance, double size) {
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double pull = distance > maxDistance ? maxDistance / distance : 1.0;
		float scale = (float) (SCALE_PER_BLOCK * size * Math.max(MIN_SCALE_DISTANCE, distance * pull));
		return new LabelPlacement(dx * pull, dy * pull, dz * pull, scale, distance);
	}
}
