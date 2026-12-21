package me.hazch.pvpclient.gui;

/**
 * After the menu key closes a screen, the keyboard keeps repeating it while it is held, and with no screen open the
 * game counts each repeat as a new press. This ignores the key until it has been seen released.
 */
public final class ReopenGuard {

	private boolean isWaitingForRelease;

	public void closedByKey() {
		isWaitingForRelease = true;
	}

	/**
	 * Asked once per tick, before that tick's presses are read.
	 *
	 * @return whether those presses may open the menu; not yet on the tick that first sees the key up, whose presses
	 *     can be repeats from before the release
	 */
	public boolean mayOpen(boolean isKeyDown) {
		boolean mayOpen = !isWaitingForRelease;
		if (!isKeyDown) {
			isWaitingForRelease = false;
		}
		return mayOpen;
	}
}
