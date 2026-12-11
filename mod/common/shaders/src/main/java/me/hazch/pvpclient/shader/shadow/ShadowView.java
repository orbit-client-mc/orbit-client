package me.hazch.pvpclient.shader.shadow;

import me.hazch.pvpclient.shader.program.PackConstants;
import me.hazch.pvpclient.shader.uniform.Celestial;
import me.hazch.pvpclient.shader.uniform.Environment;
import me.hazch.pvpclient.shader.uniform.MatrixMath;

/**
 * The camera the shadow map of a frame is drawn from. It is the one source for both the {@code shadowModelView} and
 * {@code shadowProjection} uniforms and for the pass that draws the map, so what a pack samples is what was drawn.
 *
 * <p>The view takes positions relative to the camera's eyes (the world minus {@code cameraPosition}), like the pack's own
 * {@code gbufferModelViewInverse * viewPosition}. It remembers where those eyes were, so that a map kept for a few frames can
 * be read from where the player is by then ({@link #seenFrom}).
 */
public final class ShadowView {

	private final float[] modelView;
	private final float[] projection;
	private final double eyeX;
	private final double eyeY;
	private final double eyeZ;
	private final float shadowAngle;

	private ShadowView(float[] modelView, float[] projection, double eyeX, double eyeY, double eyeZ, float shadowAngle) {
		this.modelView = modelView;
		this.projection = projection;
		this.eyeX = eyeX;
		this.eyeY = eyeY;
		this.eyeZ = eyeZ;
		this.shadowAngle = shadowAngle;
	}

	/** The shadow camera of a frame whose camera and sky are {@code environment}, for a pack that asked for {@code constants}. */
	public static ShadowView of(Environment environment, PackConstants constants) {
		ShadowSettings settings = ShadowSettings.of(constants);
		float shadowAngle = Celestial.of(environment.skyAngle(), constants.sunPathRotation(), MatrixMath.identity()).shadowAngle();
		float[] view = ShadowMatrices.modelView(shadowAngle, constants.sunPathRotation(), settings.interval(),
			environment.cameraX(), environment.cameraY(), environment.cameraZ());
		return new ShadowView(view, ShadowMatrices.projection(settings.distance()), environment.cameraX(), environment.cameraY(),
			environment.cameraZ(), shadowAngle);
	}

	/**
	 * This same map (the angle of the light, the box it covers) for a player whose eyes are now at the given place: a position
	 * relative to the new eyes is moved by the difference to what it was relative to the old ones, which is where the map has it.
	 */
	public ShadowView seenFrom(double x, double y, double z) {
		float[] moved = MatrixMath.multiply(modelView, MatrixMath.translation((float) (x - eyeX), (float) (y - eyeY), (float) (z - eyeZ)));
		return new ShadowView(moved, projection, x, y, z, shadowAngle);
	}

	/** Eye-relative positions to the shadow camera's view space. */
	public float[] modelView() {
		return modelView.clone();
	}

	public float[] projection() {
		return projection.clone();
	}

	/** Where the eyes the view is relative to are in the world. */
	public double eyeX() {
		return eyeX;
	}

	public double eyeY() {
		return eyeY;
	}

	public double eyeZ() {
		return eyeZ;
	}

	/** Which way the light comes from, as {@link Celestial#shadowAngle()}: what decides when the map is out of date. */
	public float shadowAngle() {
		return shadowAngle;
	}

	/**
	 * The view for positions relative to the player's feet, which is what the terrain's region offsets are: the eyes are
	 * {@code eyeHeight} above them.
	 */
	public float[] modelViewFromFeet(float eyeHeight) {
		return MatrixMath.multiply(modelView, MatrixMath.translation(0.0F, -eyeHeight, 0.0F));
	}

	/** Eye-relative positions to clip space: what decides which part of the world the map covers. */
	public float[] viewProjection() {
		return MatrixMath.multiply(projection, modelView);
	}
}
