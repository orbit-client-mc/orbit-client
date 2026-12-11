package me.hazch.pvpclient.hud.element;

import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** How many of something an inventory holds, adding up stack sizes. Allocates nothing. */
final class ItemTally {

	private ItemTally() {
	}

	/** @param slots inventory slots; empty ones are {@code null} */
	static <T> int count(T[] slots, Predicate<T> matches, ToIntFunction<T> sizeOf) {
		int total = 0;
		for (T slot : slots) {
			if (slot != null && matches.test(slot)) {
				total += sizeOf.applyAsInt(slot);
			}
		}
		return total;
	}
}
