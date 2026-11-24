package me.hazch.pvpclient.security.guard;

import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Entity metadata updates may carry a different value type than the one the entity registered for that id;
 * vanilla stores it anyway and crashes later with a {@link ClassCastException}.
 */
public final class SyncedDataFilter {

	private SyncedDataFilter() {
	}

	/**
	 * @param registeredTypeOf returns the type registered for an id, or {@code null} if the id is unknown
	 * @return {@code incoming} itself when every entry matches (the common case, no allocation), otherwise a
	 *     new list without the mismatching or unknown entries
	 */
	public static <T> List<T> keepMatchingTypes(List<T> incoming, ToIntFunction<T> idOf, ToIntFunction<T> typeOf, IntFunction<Integer> registeredTypeOf) {
		if (incoming.stream().allMatch(entry -> matches(entry, idOf, typeOf, registeredTypeOf))) {
			return incoming;
		}
		return incoming.stream()
			.filter(entry -> matches(entry, idOf, typeOf, registeredTypeOf))
			.toList();
	}

	private static <T> boolean matches(T entry, ToIntFunction<T> idOf, ToIntFunction<T> typeOf, IntFunction<Integer> registeredTypeOf) {
		Integer registered = registeredTypeOf.apply(idOf.applyAsInt(entry));
		return registered != null && Objects.equals(registered, typeOf.applyAsInt(entry));
	}
}
