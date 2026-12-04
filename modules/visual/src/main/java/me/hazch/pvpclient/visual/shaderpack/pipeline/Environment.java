package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * What the game knows about the world around the camera in a frame, which the uniforms about the weather, the light and the
 * camera are worked out from. The values are the game's own: nothing here is a pack's choice.
 *
 * @param cameraX            where the camera is in the world, as the frame was drawn from
 * @param previousCameraX    where it was the frame before (for motion between frames)
 * @param skyAngle           the world's celestial angle: 0 at noon, a quarter at sunset, a half at midnight
 * @param moonPhase          0 to 7
 * @param eyeBlockLight      the light from blocks where the player's eyes are, 0 to 15
 * @param eyeSkyLight        the light from the sky there, 0 to 15
 * @param eyeBlockLightSmooth the same two, smoothed over time (fractional)
 * @param eyeFluid           0 in the air, 1 with the eyes in water, 2 in lava
 * @param rain               how hard it rains, 0 to 1
 * @param thunder            how hard it thunders, 0 to 1
 * @param wetness            how wet the world is, rain smoothed over time, 0 to 1
 * @param nightVision        the strength of the night vision effect, 0 to 1
 * @param blindness          the strength of the blindness effect, 0 to 1
 * @param screenBrightness   the brightness option, 0 to 1
 * @param centerDepthSmooth  the depth at the centre of the screen, smoothed over time (0.5 when nothing measures it)
 * @param temperature        the temperature of the biome the camera is in
 * @param rainfall           its downfall
 * @param biome              its number
 * @param fogColor           the colour the fog and the horizon are drawn with, red green blue 0 to 1
 * @param skyColor           the colour of the sky overhead
 */
public record Environment(
	double cameraX, double cameraY, double cameraZ,
	double previousCameraX, double previousCameraY, double previousCameraZ,
	float skyAngle, int moonPhase,
	int eyeBlockLight, int eyeSkyLight, float eyeBlockLightSmooth, float eyeSkyLightSmooth,
	int eyeFluid,
	float rain, float thunder, float wetness,
	float nightVision, float blindness, float screenBrightness,
	float centerDepthSmooth,
	float temperature, float rainfall, int biome,
	float[] fogColor, float[] skyColor) {

	/** What a pack sees with no world at all: a clear noon in the plains, the player standing in the open at the origin. */
	public static final Environment NEUTRAL = new Environment(
		0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
		0.0F, 0,
		0, 15, 0.0F, 15.0F,
		0,
		0.0F, 0.0F, 0.0F,
		0.0F, 0.0F, 0.5F,
		0.5F,
		0.8F, 0.4F, 1,
		new float[] {0.75F, 0.85F, 1.0F}, new float[] {0.47F, 0.65F, 1.0F});

	public Environment {
		fogColor = checked(fogColor);
		skyColor = checked(skyColor);
	}

	@Override
	public float[] fogColor() {
		return fogColor.clone();
	}

	@Override
	public float[] skyColor() {
		return skyColor.clone();
	}

	private static float[] checked(float[] color) {
		if (color.length != 3) {
			throw new IllegalArgumentException("A colour has 3 values, not " + color.length);
		}
		return color.clone();
	}
}
