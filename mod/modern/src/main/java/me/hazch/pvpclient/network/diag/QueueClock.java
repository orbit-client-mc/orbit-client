package me.hazch.pvpclient.network.diag;

/**
 * When each packet waiting for the game thread was handed over, oldest first, so its wait is known when it runs.
 * The game's queue holds no times of its own. Each time is kept with the entry it belongs to, and a wait is only
 * given for that same entry: packets queued while nothing was measured are skipped, not paired with another's time.
 * Callers hold this object's lock while they add to the queue and note the time, and while they take from it and
 * ask for the wait.
 */
public final class QueueClock {

	public static final QueueClock INSTANCE = new QueueClock();

	private static final int INITIAL_CAPACITY = 256;
	/** Returned when nothing was noted: the wait is unknown. */
	public static final long UNKNOWN = -1;

	private Object[] entries = new Object[INITIAL_CAPACITY];
	private long[] times = new long[INITIAL_CAPACITY];
	private int head;
	private int size;

	QueueClock() {
	}

	/** {@code entry} joined the end of the queue at {@code nowNanos}. */
	public void queued(Object entry, long nowNanos) {
		if (size == times.length) {
			grow();
		}
		int slot = (head + size) % times.length;
		entries[slot] = entry;
		times[slot] = nowNanos;
		size++;
	}

	/** {@code entry} left the front of the queue: how long it waited, or {@link #UNKNOWN} when it was not noted. */
	public long taken(Object entry, long nowNanos) {
		if (size == 0 || entries[head] != entry) {
			return UNKNOWN;
		}
		long queuedAt = times[head];
		entries[head] = null;
		head = (head + 1) % times.length;
		size--;
		return nowNanos - queuedAt;
	}

	/** Forgets every noted entry, so none is kept alive or paired after measuring stops or starts again. */
	public synchronized void clear() {
		for (int i = 0; i < size; i++) {
			entries[(head + i) % entries.length] = null;
		}
		head = 0;
		size = 0;
	}

	/** A frozen game thread lets the queue grow; it never drops a time, which would lose that packet's wait. */
	private void grow() {
		Object[] largerEntries = new Object[entries.length * 2];
		long[] largerTimes = new long[times.length * 2];
		for (int i = 0; i < size; i++) {
			int slot = (head + i) % times.length;
			largerEntries[i] = entries[slot];
			largerTimes[i] = times[slot];
		}
		entries = largerEntries;
		times = largerTimes;
		head = 0;
	}
}
