package me.hazch.pvpclient.pvp.input;

import java.util.function.BiConsumer;
import java.util.function.IntPredicate;
import java.util.function.ToIntFunction;

/**
 * Opening a screen releases every key binding, and vanilla never reads the real key state again when the
 * screen closes: holding W (or sprint) while closing the inventory leaves the player standing still until the
 * key is pressed again. This re-reads the physical state of the given bindings.
 */
public final class KeyResync {

	/** 1.8.9 encodes mouse buttons as {@code button - 100}; 0 means unbound. */
	private static final int MOUSE_OFFSET = 100;

	private KeyResync() {
	}

	public static <T> void resync(Iterable<T> bindings, ToIntFunction<T> keyCodeOf, IntPredicate isKeyDown,
		IntPredicate isMouseButtonDown, BiConsumer<T, Boolean> setPressed) {
		for (T binding : bindings) {
			int code = keyCodeOf.applyAsInt(binding);
			boolean down = code > 0 ? isKeyDown.test(code) : code < 0 && isMouseButtonDown.test(code + MOUSE_OFFSET);
			setPressed.accept(binding, down);
		}
	}
}
