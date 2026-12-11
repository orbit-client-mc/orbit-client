package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import me.hazch.pvpclient.core.config.Option;
import org.junit.jupiter.api.Test;

/** The client only loads the options in {@link VisualOptions#ALL}; reading one that is missing from it crashes the game. */
class VisualOptionsRegistrationTest {

	@Test
	void everyOptionDeclaredIsInTheListTheClientRegisters() throws IllegalAccessException {
		List<String> missing = new ArrayList<>();
		for (Field field : VisualOptions.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) && Option.class.isAssignableFrom(field.getType())
					&& !VisualOptions.ALL.contains(field.get(null))) {
				missing.add(field.getName());
			}
		}
		assertThat(missing).as("options declared in VisualOptions but not in ALL").isEmpty();
	}

	@Test
	void noOptionIsListedTwice() {
		assertThat(VisualOptions.ALL).doesNotHaveDuplicates();
	}
}
