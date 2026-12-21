package me.hazch.pvpclient.pvp.movement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MovementStatusLinesTest {

	private final MovementStatusLines lines = MovementStatusLines.of("Sprint", "Auto", "Sneak");

	@Test
	void nothingShowsWhileNeitherKeyIsOn() {
		assertThat(lines.showing(false, false, false)).isEmpty();
	}

	@Test
	void aLatchedSprintShowsAlone() {
		assertThat(lines.showing(false, true, false)).containsExactly("Sprint");
	}

	@Test
	void aLatchedSneakShowsAlone() {
		assertThat(lines.showing(false, false, true)).containsExactly("Sneak");
	}

	@Test
	void bothLatchedShowSprintFirst() {
		assertThat(lines.showing(false, true, true)).containsExactly("Sprint", "Sneak");
	}

	@Test
	void alwaysSprintingReplacesTheLatchedSprint() {
		assertThat(lines.showing(true, true, false)).containsExactly("Auto");
		assertThat(lines.showing(true, false, true)).containsExactly("Auto", "Sneak");
	}

	@Test
	void theSameListIsReturnedEveryFrame() {
		assertThat(lines.showing(false, true, true)).isSameAs(lines.showing(false, true, true));
	}

	@Test
	void bracketedTextsKeepTheirOrder() {
		MovementStatusLines bracketed = MovementStatusLines.inBrackets("Sprint", "Auto", "Sneak");

		assertThat(bracketed.both()).containsExactly("[Sprint]", "[Sneak]");
		assertThat(bracketed.alwaysAndSneak()).containsExactly("[Auto]", "[Sneak]");
	}
}
