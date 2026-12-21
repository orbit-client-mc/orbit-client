package me.hazch.pvpclient.network.diag;

/**
 * Whether the connection diagnostics are wanted now: the overlay or the ping element is shown, or the HUD is being
 * edited. While they are not, the per-packet hooks cost one volatile read and record nothing. Read from any thread,
 * set from the game thread.
 */
public final class NetMeasuring {

	private static volatile boolean active;

	private NetMeasuring() {
	}

	public static boolean isActive() {
		return active;
	}

	/**
	 * Every tick. Turning on starts the numbers over, so nothing from before the pause mixes into them; either way the
	 * queue's noted times are dropped, since packets go through it unnoted while off.
	 */
	static void set(boolean wanted) {
		if (wanted == active) {
			return;
		}
		active = wanted;
		// After the flag: an add that saw it on and takes the lock later finds it off and notes nothing.
		QueueClock.INSTANCE.clear();
		if (wanted) {
			NetStats.INSTANCE.startOver();
		}
	}
}
