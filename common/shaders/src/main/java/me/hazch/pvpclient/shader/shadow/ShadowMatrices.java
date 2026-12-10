package me.hazch.pvpclient.shader.shadow;

import me.hazch.pvpclient.shader.uniform.Celestial;
import me.hazch.pvpclient.shader.uniform.MatrixMath;

/**
 * The camera the shadow map is drawn from, for {@code shadowModelView} and {@code shadowProjection}: an orthographic box
 * around the player, looking along the light. The view is centred on the player (positions are relative to the camera), is
 * pushed back 100 blocks along the light so the box reaches the sky, and is snapped to a grid so the map's texels stay put
 * when the player walks.
 */
public final class ShadowMatrices {

	/** The orthographic depth range packs are written against: near and far planes of the box, behind the 100 blocks. */
	public static final float NEAR = 0.05F;
	public static final float FAR = 256.0F;
	/** How far back from the player along the light the shadow camera stands. */
	public static final float BACK_OFF = 100.0F;
	/** The default size of a cell of the grid the shadow map snaps to, when the pack does not say. */
	public static final float DEFAULT_INTERVAL = 2.0F;

	private static final float QUARTER_TURN_DEGREES = 90.0F;
	private static final float FULL_TURN_DEGREES = 360.0F;
	private static final float SHADOW_NIGHT_SHIFT = 0.25F;
	private static final float SHADOW_DAY_SHIFT = 0.75F;

	private ShadowMatrices() {
	}

	/** The box covers {@code halfPlane} blocks each way around the player: {@code shadowDistance} of the pack. */
	public static float[] projection(float halfPlane) {
		return MatrixMath.ortho(-halfPlane, halfPlane, -halfPlane, halfPlane, NEAR, FAR);
	}

	/**
	 * @param shadowAngle      {@link Celestial#shadowAngle()}
	 * @param sunPathRotation  the tilt of the sun's path, degrees
	 * @param interval         the size of the snapping grid in blocks; 0 for none
	 * @param cameraX          where the player's camera is in the world
	 */
	public static float[] modelView(float shadowAngle, float sunPathRotation, float interval, double cameraX, double cameraY,
			double cameraZ) {
		float skyAngle = shadowAngle < SHADOW_NIGHT_SHIFT ? shadowAngle + SHADOW_DAY_SHIFT : shadowAngle - SHADOW_NIGHT_SHIFT;
		float[] view = MatrixMath.translation(0.0F, 0.0F, -BACK_OFF);
		view = MatrixMath.multiply(view, MatrixMath.rotationX(QUARTER_TURN_DEGREES));
		view = MatrixMath.multiply(view, MatrixMath.rotationZ(skyAngle * -FULL_TURN_DEGREES));
		view = MatrixMath.multiply(view, MatrixMath.rotationX(sunPathRotation));
		if (Math.abs(interval) > 0.0F) {
			float half = interval / 2.0F;
			view = MatrixMath.multiply(view, MatrixMath.translation(
				(float) (cameraX % interval) - half, (float) (cameraY % interval) - half, (float) (cameraZ % interval) - half));
		}
		return view;
	}
}
