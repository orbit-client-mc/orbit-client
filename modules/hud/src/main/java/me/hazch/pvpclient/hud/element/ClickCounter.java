package me.hazch.pvpclient.hud.element;

/** Clicks in the last second, from a ring of the most recent click times (no allocation per click). */
final class ClickCounter {

	static final long WINDOW_MILLIS = 1000;
	/** More than anyone clicks in a second; older clicks are overwritten. */
	static final int CAPACITY = 64;

	private final long[] times = new long[CAPACITY];
	private int next;
	private int size;

	void click(long nowMillis) {
		times[next] = nowMillis;
		next = (next + 1) % CAPACITY;
		size = Math.min(size + 1, CAPACITY);
	}

	int perSecond(long nowMillis) {
		int count = 0;
		for (int i = 0; i < size; i++) {
			if (nowMillis - times[i] < WINDOW_MILLIS) {
				count++;
			}
		}
		return count;
	}
}
