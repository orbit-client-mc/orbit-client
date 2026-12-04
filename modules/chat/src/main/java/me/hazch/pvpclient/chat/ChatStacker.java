package me.hazch.pvpclient.chat;

import java.util.List;
import java.util.Objects;

/**
 * Tracks a run of identical chat messages so they show as one with a count. It remembers the last message added:
 * its text, the stored entry and the drawn lines it became, which are what has to go when the next one repeats it.
 *
 * @param <M> a stored message
 * @param <L> a drawn line (a long message wraps into several)
 */
public final class ChatStacker<M, L> {

	private String key;
	private M newest;
	private List<L> lines = List.of();
	private int count;

	/** Whether a message with {@code nextKey} repeats the last one, which must still be the newest stored. */
	public boolean repeats(String nextKey, M currentNewest) {
		return key != null && !nextKey.isBlank() && key.equals(nextKey) && newest == currentNewest;
	}

	/** The count the next message will show if it repeats the last one. */
	public int nextCount() {
		return count + 1;
	}

	/** The drawn lines of the last message. */
	public List<L> lines() {
		return lines;
	}

	/** Call after adding a message. */
	public void remember(String addedKey, M added, List<L> addedLines) {
		Objects.requireNonNull(addedKey, "addedKey");
		count = addedKey.equals(key) ? count + 1 : 1;
		key = addedKey;
		newest = added;
		lines = List.copyOf(addedLines);
	}

	/** The chat was cleared or rebuilt: nothing remembered is on screen any more. */
	public void forget() {
		key = null;
		newest = null;
		lines = List.of();
		count = 0;
	}
}
