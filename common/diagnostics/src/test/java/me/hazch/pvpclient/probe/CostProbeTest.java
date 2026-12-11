package me.hazch.pvpclient.probe;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CostProbeTest {

	private final CostProbe probe = new CostProbe("coste de prueba", "Cosas");

	@Test
	void leavesTheGameAloneUntilTheMeterHoldsIt() {
		assertThat(probe.shouldSkip()).isFalse();
		assertThat(probe.isHeld()).isFalse();
		assertThat(probe.activity()).isZero();
	}

	@Test
	void skipsOnlyOnTheSideTheMeterCallsOn() {
		probe.force(true);
		assertThat(probe.shouldSkip()).isTrue();

		probe.force(false);
		assertThat(probe.shouldSkip()).isFalse();
	}

	/** Both sides have to count, or a run with nothing to hide would look like one with something. */
	@Test
	void countsTheWorkOnBothSides() {
		probe.force(true);
		probe.shouldSkip();
		probe.force(false);
		probe.shouldSkip();
		probe.shouldSkip();

		assertThat(probe.activity()).isEqualTo(3);
	}

	@Test
	void goesBackToTheWholeGameWhenReleased() {
		probe.force(true);

		probe.release();

		assertThat(probe.isHeld()).isFalse();
		assertThat(probe.shouldSkip()).isFalse();
	}

	@Test
	void theReportGivesTheWorkPerFrame() {
		assertThat(probe.detail(450, 100)).isEqualTo("Cosas: 4.5 por fotograma");
		assertThat(probe.detail(0, 0)).isEqualTo("Cosas: 0.0 por fotograma");
	}

	@Test
	void theReportSaysWhatShareOfTheCandidatesWasSkippable() {
		probe.force(false);
		for (int i = 0; i < 4; i++) {
			probe.consider();
		}
		probe.shouldSkip();
		probe.shouldSkip();
		probe.shouldSkip();

		assertThat(probe.detail(3, 1)).isEqualTo("Cosas: 3.0 por fotograma (el 75 % de las que había)");
	}

	@Test
	void aNewMeasurementForgetsTheShareOfTheLastOne() {
		probe.force(true);
		probe.consider();
		probe.shouldSkip();
		probe.release();

		probe.force(true);
		probe.consider();
		probe.consider();
		probe.shouldSkip();

		assertThat(probe.detail(1, 1)).endsWith("(el 50 % de las que había)");
	}
}
