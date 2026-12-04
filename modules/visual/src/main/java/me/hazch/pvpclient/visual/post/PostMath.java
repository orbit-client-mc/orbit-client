package me.hazch.pvpclient.visual.post;

/** Settings of the post-processing passes turned into shader values. Pure, so it is unit tested. */
public final class PostMath {

	/** Motion blur strength is defined at 60 FPS and stays the same, in time, at any frame rate. */
	private static final double REFERENCE_FRAME_NANOS = 1.0E9 / 60.0;
	private static final long MIN_FRAME_NANOS = 500_000L;
	private static final long MAX_FRAME_NANOS = 100_000_000L;
	/** Strongest share of the previous frame kept (at 60 FPS); more turns into smearing. */
	private static final double MAX_RETENTION = 0.9;
	private static final float PERCENT = 100.0F;

	private PostMath() {
	}

	/**
	 * Share of the previous blurred frame kept this frame, for a strength in percent and the time the frame
	 * took. Higher frame rates keep more per frame, so the trail lasts the same time.
	 */
	public static float retention(int strengthPercent, long frameNanos) {
		double perReferenceFrame = Math.max(0, Math.min(PERCENT, strengthPercent)) / PERCENT * MAX_RETENTION;
		long frame = Math.max(MIN_FRAME_NANOS, Math.min(MAX_FRAME_NANOS, frameNanos));
		return (float) Math.pow(perReferenceFrame, frame / REFERENCE_FRAME_NANOS);
	}

	/** Percent to 0..1. */
	public static float fraction(int percent) {
		return Math.max(0, Math.min(PERCENT, percent)) / PERCENT;
	}

	/** Percent to a plain factor (100 % is 1), for settings that may go below 0 or above 100. */
	public static float scaled(int percent) {
		return percent / PERCENT;
	}

	/**
	 * Whether the colour grade, with these settings in percent, leaves the picture as it is: every value at its default. Its pass is
	 * then a full-screen copy for nothing.
	 */
	public static boolean isNeutralGrade(int brightness, int contrast, int gamma, int saturation, int vibrance, int temperature, int tint) {
		return brightness == 0 && contrast == 100 && gamma == 100 && saturation == 100 && vibrance == 0 && temperature == 0 && tint == 0;
	}

	/** Size of the half-resolution bloom targets, never zero. */
	public static int half(int size) {
		return Math.max(1, size / 2);
	}
}
