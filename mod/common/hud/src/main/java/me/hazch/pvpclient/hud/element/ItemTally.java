package me.hazch.pvpclient.hud.element;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** How many of something an inventory holds, adding up stack sizes. Allocates nothing. */
public final class ItemTally {

	private ItemTally() {
	}

	/** @param slots inventory slots; empty ones are {@code null} */
	public static <T> int count(T[] slots, Predicate<T> matches, ToIntFunction<T> sizeOf) {
		int total = 0;
		for (T slot : slots) {
			if (slot != null && matches.test(slot)) {
				total += sizeOf.applyAsInt(slot);
			}
		}
		return total;
	}

	/** @param slots inventory slots, read by index so no iterator is made; empty ones may be {@code null} */
	public static <T> int count(List<T> slots, Predicate<T> matches, ToIntFunction<T> sizeOf) {
		int total = 0;
		for (int i = 0; i < slots.size(); i++) {
			T slot = slots.get(i);
			if (slot != null && matches.test(slot)) {
				total += sizeOf.applyAsInt(slot);
			}
		}
		return total;
	}
}
