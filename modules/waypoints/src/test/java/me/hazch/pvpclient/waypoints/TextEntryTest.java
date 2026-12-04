package me.hazch.pvpclient.waypoints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextEntryTest {

	@Test
	void typingAppendsUpToTheLimit() {
		TextEntry entry = TextEntry.of("ab", 3).type('c').type('d');

		assertThat(entry.text()).isEqualTo("abc");
	}

	@Test
	void ignoresCharactersThatAreNotText() {
		TextEntry entry = TextEntry.of("a", 8).type('\n').type('\0').type('§').type('\u007F');

		assertThat(entry.text()).isEqualTo("a");
	}

	@Test
	void erasingRemovesTheLastCharacterAndStopsAtEmpty() {
		assertThat(TextEntry.of("ab", 8).erase().text()).isEqualTo("a");
		assertThat(TextEntry.of("", 8).erase().text()).isEmpty();
		assertThat(TextEntry.of("a😀", 8).erase().text()).isEqualTo("a");
	}
}
