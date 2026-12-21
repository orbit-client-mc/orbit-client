package me.hazch.pvpclient.hud.element;

/** Clicks in the last second, from a ring of the most recent click times (no allocation per click). */
public final class ClickCounter {

	public static final long WINDOW_MILLIS = 1000;
	/** More than anyone clicks in a second; older clicks are overwritten. */
	public static final int CAPACITY = 64;

	private final long[] times = new long[CAPACITY];
	private int next;
	private int size;

	public void click(long nowMillis) {
		times[next] = nowMillis;
		next = (next + 1) % CAPACITY;
		size = Math.min(size + 1, CAPACITY);
	}

	public int perSecond(long nowMillis) {
		int count = 0;
		for (int i = 0; i < size; i++) {
			if (nowMillis - times[i] < WINDOW_MILLIS) {
				count++;
			}
		}
		return count;
	}
}
