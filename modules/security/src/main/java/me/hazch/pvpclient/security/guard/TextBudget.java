package me.hazch.pvpclient.security.guard;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Function;

/**
 * Detects "translation bombs": chat components whose arguments reference each other so that the flattened
 * text grows exponentially ({@code %1$s%1$s...} nested a few levels deep freezes the client on render).
 *
 * <p>Vanilla's component iterator is lazy, so walking it with a budget costs at most {@code limit} steps
 * no matter how large the full expansion would be.
 */
public final class TextBudget {

	/** Real chat lines, titles and book pages use a few dozen components; this leaves a wide margin. */
	public static final int MAX_COMPONENTS = 4_096;

	private TextBudget() {
	}

	/**
	 * @param flatten     iterates every component of a text, including nested ones
	 * @param hoverTextOf the text shown on hover for a component, or {@code null}
	 */
	public static <T> boolean exceeds(T root, Function<T, Iterator<T>> flatten, Function<T, T> hoverTextOf, int limit) {
		Set<T> seenHovers = Collections.newSetFromMap(new IdentityHashMap<>());
		Deque<Iterator<T>> pending = new ArrayDeque<>();
		pending.push(flatten.apply(root));
		int visited = 0;
		while (!pending.isEmpty()) {
			Iterator<T> current = pending.peek();
			if (!current.hasNext()) {
				pending.pop();
				continue;
			}
			T component = current.next();
			if (++visited > limit) {
				return true;
			}
			T hover = hoverTextOf.apply(component);
			if (hover != null && seenHovers.add(hover)) {
				pending.push(flatten.apply(hover));
			}
		}
		return false;
	}
}
