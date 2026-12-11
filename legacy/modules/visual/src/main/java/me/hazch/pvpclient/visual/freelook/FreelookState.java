package me.hazch.pvpclient.visual.freelook;

/**
 * The freelook camera angles and when they apply. The player's own rotation is never part of this: it is only
 * copied when freelook starts. No game classes, so it is testable without the game.
 */
public final class FreelookState {

	/** What an {@link #update} did. */
	public enum Change {
		NONE,
		STARTED,
		STOPPED
	}

	/** Degrees per unit of mouse movement, as in the game's own turn of the player. */
	private static final double DEGREES_PER_UNIT = 0.15;
	private static final float MAX_PITCH = 90.0F;

	private boolean active;
	private boolean wasDown;
	private float yaw;
	private float pitch;

	/**
	 * Call once per frame. While not {@code allowed} freelook ends; a key already down then does not start it
	 * again until it is pressed anew.
	 */
	public Change update(boolean keyDown, boolean allowed, FreelookMode mode, float startYaw, float startPitch) {
		boolean pressed = keyDown && !wasDown;
		wasDown = keyDown;
		if (active) {
			boolean ends = !allowed || (mode == FreelookMode.HOLD ? !keyDown : pressed);
			if (!ends) {
				return Change.NONE;
			}
			active = false;
			return Change.STOPPED;
		}
		if (!allowed || !pressed) {
			return Change.NONE;
		}
		active = true;
		yaw = startYaw;
		pitch = startPitch;
		return Change.STARTED;
	}

	/** Turns the camera with a mouse movement; false while inactive, when it should turn the player as usual. */
	public boolean turn(float yawDelta, float pitchDelta, boolean invertPitch) {
		if (!active) {
			return false;
		}
		float vertical = invertPitch ? -pitchDelta : pitchDelta;
		yaw = (float) (yaw + yawDelta * DEGREES_PER_UNIT);
		pitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, (float) (pitch - vertical * DEGREES_PER_UNIT)));
		return true;
	}

	public boolean active() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}
}
