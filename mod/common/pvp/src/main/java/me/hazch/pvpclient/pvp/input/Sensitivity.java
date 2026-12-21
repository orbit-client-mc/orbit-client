package me.hazch.pvpclient.pvp.input;

/** Maps the precise sensitivity settings onto the vanilla camera maths. */
public final class Sensitivity {

	/** The vanilla slider shows its 0..1 value as 0..200 %. */
	private static final float SLIDER_PERCENT = 200.0F;
	private static final float PERCENT = 100.0F;

	private Sensitivity() {
	}

	/** Value of {@code options.mouseSensitivity} that the vanilla slider would show as {@code percent} %. */
	public static float optionValue(int percent) {
		return percent / SLIDER_PERCENT;
	}

	/** Pitch change scaled by the vertical sensitivity ({@code 100} leaves it as it is). */
	public static float vertical(float pitchDelta, int verticalPercent) {
		return pitchDelta * verticalPercent / PERCENT;
	}

	/** The same for the camera maths of 26.x, which turns the player by doubles. */
	public static double vertical(double pitchDelta, int verticalPercent) {
		return pitchDelta * verticalPercent / PERCENT;
	}
}
