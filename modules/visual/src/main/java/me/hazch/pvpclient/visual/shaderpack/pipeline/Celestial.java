package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * Where the sun, the moon and "up" are, in the view space of the camera, for the uniforms {@code sunPosition},
 * {@code moonPosition}, {@code shadowLightPosition} and {@code upPosition}, and the angles {@code sunAngle} and
 * {@code shadowAngle}. The bodies are 100 blocks away in their direction, which is how OptiFine reports them.
 *
 * <p>{@code skyAngle} is the game's own celestial angle (0 at noon, a quarter at sunset, a half at midnight). The sun follows
 * the vanilla sky transformation: a turn of -90 degrees about Y, a tilt of {@code sunPathRotation} about Z, and the day's turn
 * about X.
 */
public record Celestial(float skyAngle, float sunAngle, float shadowAngle, boolean isDay,
		float[] sunPosition, float[] moonPosition, float[] shadowLightPosition, float[] upPosition) {

	private static final float DISTANCE = 100.0F;
	private static final float SUNSET_ANGLE = 0.75F;
	private static final float SUN_ANGLE_SHIFT = 0.25F;
	private static final float HALF_DAY = 0.5F;
	private static final float FULL_TURN_DEGREES = 360.0F;
	private static final float QUARTER_TURN_DEGREES = 90.0F;

	/** {@code modelView} is the camera matrix of the frame (the world's modelview, 16 floats, column-major). */
	public static Celestial of(float skyAngle, float sunPathRotation, float[] modelView) {
		float sunAngle = sunAngle(skyAngle);
		boolean day = sunAngle <= HALF_DAY;
		float shadowAngle = day ? sunAngle : sunAngle - HALF_DAY;

		float[] fixed = MatrixMath.multiply(modelView, MatrixMath.rotationY(-QUARTER_TURN_DEGREES));
		float[] celestial = MatrixMath.multiply(fixed, MatrixMath.multiply(MatrixMath.rotationZ(sunPathRotation),
			MatrixMath.rotationX(skyAngle * FULL_TURN_DEGREES)));
		float[] sun = direction(celestial, DISTANCE);
		float[] moon = direction(celestial, -DISTANCE);
		float[] up = direction(fixed, DISTANCE);
		return new Celestial(skyAngle, sunAngle, shadowAngle, day, sun, moon, day ? sun : moon, up);
	}

	/** 0 at sunrise, a quarter at noon, a half at sunset, three quarters at midnight. */
	public static float sunAngle(float skyAngle) {
		return skyAngle < SUNSET_ANGLE ? skyAngle + SUN_ANGLE_SHIFT : skyAngle - SUNSET_ANGLE;
	}

	private static float[] direction(float[] matrix, float y) {
		float[] moved = MatrixMath.transform(matrix, 0.0F, y, 0.0F, 0.0F);
		return new float[] {moved[0], moved[1], moved[2]};
	}

	@Override
	public float[] sunPosition() {
		return sunPosition.clone();
	}

	@Override
	public float[] moonPosition() {
		return moonPosition.clone();
	}

	@Override
	public float[] shadowLightPosition() {
		return shadowLightPosition.clone();
	}

	@Override
	public float[] upPosition() {
		return upPosition.clone();
	}
}
