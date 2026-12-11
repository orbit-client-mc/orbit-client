package me.hazch.pvpclient.shader.uniform;

import me.hazch.pvpclient.shader.program.PackConstants;

/**
 * The uniforms that follow a target slowly instead of jumping to it: the light where the player's eyes are
 * ({@code eyeBrightnessSmooth}), how wet the world is ({@code wetness}) and the depth at the centre of the screen
 * ({@code centerDepthSmooth}). Each closes half of the distance to its target in a time the pack sets (its half-life, in tenths of a
 * second: 10 is one second, as Iris reads the pack's {@code *Halflife} constants). Immutable: each frame gives a new value.
 *
 * @param eyeBlockLight the smoothed block light at the eyes, 0 to 15
 * @param eyeSkyLight   the smoothed sky light at the eyes, 0 to 15
 * @param wetness       0 to 1
 * @param centerDepth   0 to 1
 */
public record Smoothed(float eyeBlockLight, float eyeSkyLight, float wetness, float centerDepth) {

	private static final float HALFLIFE_UNITS_PER_SECOND = 10.0F;

	/** The first frame: no history to move from, so the values start at their targets (dry, whatever the rain). */
	public static Smoothed start(int eyeBlockLight, int eyeSkyLight, float centerDepth) {
		return new Smoothed(eyeBlockLight, eyeSkyLight, 0.0F, centerDepth);
	}

	public Smoothed advance(int eyeBlockTarget, int eyeSkyTarget, float rain, float centerDepthTarget, PackConstants constants,
			float frameSeconds) {
		float wetnessHalflife = rain > wetness ? constants.wetnessHalflife() : constants.drynessHalflife();
		return new Smoothed(
			toward(eyeBlockLight, eyeBlockTarget, constants.eyeBrightnessHalflife(), frameSeconds),
			toward(eyeSkyLight, eyeSkyTarget, constants.eyeBrightnessHalflife(), frameSeconds),
			toward(wetness, rain, wetnessHalflife, frameSeconds),
			toward(centerDepth, centerDepthTarget, constants.centerDepthHalflife(), frameSeconds));
	}

	/** {@code value} moved toward {@code target}: half of the distance is closed in {@code halflife} tenths of a second. */
	static float toward(float value, float target, float halflife, float seconds) {
		if (!(halflife > 0.0F)) {
			return target;
		}
		double remaining = Math.pow(0.5, seconds * HALFLIFE_UNITS_PER_SECOND / halflife);
		return (float) (target + (value - target) * remaining);
	}
}
