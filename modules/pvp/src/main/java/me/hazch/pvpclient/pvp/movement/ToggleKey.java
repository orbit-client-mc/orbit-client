package me.hazch.pvpclient.pvp.movement;

/** A key that stays down after one press until it is pressed again. */
final class ToggleKey {

	private boolean latched;

	/** The presses since the last call; each one flips the latch. */
	void presses(int count) {
		if (count % 2 != 0) {
			latched = !latched;
		}
	}

	boolean latched() {
		return latched;
	}

	void reset() {
		latched = false;
	}

	/** Whether the game should see the key as down: really held, or latched while the latch applies. */
	boolean isDown(boolean held, boolean latchApplies) {
		return held || latched && latchApplies;
	}
}
