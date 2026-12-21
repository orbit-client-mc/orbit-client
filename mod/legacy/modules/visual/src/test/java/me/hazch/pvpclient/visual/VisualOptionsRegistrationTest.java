package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import me.hazch.pvpclient.core.config.Option;
import org.junit.jupiter.api.Test;

/**
 * The client only loads the options in {@link LegacyVisualOptions#ALL}; reading one that is missing from it crashes
 * the game. Both the shared {@link VisualOptions} and the 1.8.9-only ones must be in it.
 */
class VisualOptionsRegistrationTest {

	@Test
	void everyOptionDeclaredIsInTheListTheClientRegisters() throws IllegalAccessException {
		List<String> missing = new ArrayList<>();
		for (Class<?> declaring : List.of(VisualOptions.class, LegacyVisualOptions.class)) {
			for (Field field : declaring.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()) && Option.class.isAssignableFrom(field.getType())
						&& !LegacyVisualOptions.ALL.contains(field.get(null))) {
					missing.add(declaring.getSimpleName() + "." + field.getName());
				}
			}
		}
		assertThat(missing).as("options declared but not in LegacyVisualOptions.ALL").isEmpty();
	}

	@Test
	void noOptionIsListedTwice() {
		assertThat(LegacyVisualOptions.ALL).doesNotHaveDuplicates();
	}
}
