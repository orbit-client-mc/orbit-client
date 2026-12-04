package me.hazch.pvpclient.pvp.movement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ToggleKeyTest {

	private final ToggleKey key = new ToggleKey();

	@Test
	void eachPressFlipsTheLatch() {
		key.presses(1);
		assertThat(key.latched()).isTrue();

		key.presses(1);
		assertThat(key.latched()).isFalse();
	}

	@Test
	void twoPressesWithinOneTickCancelOut() {
		key.presses(2);

		assertThat(key.latched()).isFalse();
	}

	@Test
	void staysDownAfterTheKeyIsReleasedWhileLatched() {
		key.presses(1);

		assertThat(key.isDown(false, true)).isTrue();
	}

	@Test
	void heldKeyAlwaysCounts() {
		assertThat(key.isDown(true, false)).isTrue();
	}

	@Test
	void latchIsIgnoredWhileItDoesNotApply() {
		key.presses(1);

		assertThat(key.isDown(false, false)).isFalse();
		assertThat(key.latched()).isTrue();
	}

	@Test
	void resetReleasesTheLatch() {
		key.presses(1);

		key.reset();

		assertThat(key.isDown(false, true)).isFalse();
	}
}
