package me.hazch.pvpclient.performance.nametag;

/**
 * The world-space axes of a name tag's text plane. Vanilla draws every label with
 * {@code rotate(-cameraYaw, Y) · rotate(cameraPitch, X) · scale(-s, -s, s)}, so a point (x, y) of the text lands
 * at {@code origin + x · xAxis + y · yAxis}. Every label of a frame shares these two vectors, which is what lets
 * all of them be drawn in one call.
 */
public record LabelBasis(float xAxisX, float xAxisY, float xAxisZ, float yAxisX, float yAxisY, float yAxisZ) {

	/** Vanilla's {@code 0.016666668F * 1.6F}. */
	public static final float SCALE = 0.016666668F * 1.6F;

	public static LabelBasis of(float cameraYaw, float cameraPitch, float scale) {
		double yaw = Math.toRadians(-cameraYaw);
		double pitch = Math.toRadians(cameraPitch);
		float cosYaw = (float) Math.cos(yaw);
		float sinYaw = (float) Math.sin(yaw);
		float cosPitch = (float) Math.cos(pitch);
		float sinPitch = (float) Math.sin(pitch);
		return new LabelBasis(
			-scale * cosYaw, 0.0F, scale * sinYaw,
			-scale * sinYaw * sinPitch, -scale * cosPitch, -scale * cosYaw * sinPitch
		);
	}
}
