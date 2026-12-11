package me.hazch.pvpclient.visual.bench;

/**
 * Where the camera looks at each tick of the run. The player hovers in one place and only turns, so that every run sees the same
 * thing in the same order, whatever the frame rate: the path is a function of the tick, not of the frame.
 *
 * <p>One lap is a whole turn of the head (30 seconds) with the head going up and down once. The yaw is never wrapped: the view is
 * interpolated between the angle of the last tick and this one, and going from 359.7 to 0.3 would spin it back a whole turn in
 * between.
 */
public final class CameraPath {

	/** Ticks of one lap; the path repeats itself after this many. */
	static final int LAP_TICKS = 600;
	/** Degrees the head turns each tick: a whole turn per lap. */
	static final double YAW_PER_TICK = 360.0 / LAP_TICKS;
	/** Looking a little down at the middle of the lap, from 15 degrees up to 35 down at the extremes. */
	static final double PITCH_CENTER = 10.0;
	static final double PITCH_AMPLITUDE = 25.0;

	private CameraPath() {
	}

	public static float yawAt(int tick) {
		return (float) (tick * YAW_PER_TICK);
	}

	public static float pitchAt(int tick) {
		return (float) (PITCH_CENTER + PITCH_AMPLITUDE * Math.sin(2.0 * Math.PI * tick / LAP_TICKS));
	}
}
