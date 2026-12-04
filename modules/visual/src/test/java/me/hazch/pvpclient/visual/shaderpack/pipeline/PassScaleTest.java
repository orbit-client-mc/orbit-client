package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** {@code scale.composite3=0.25}: the part of the screen a pass draws into. */
class PassScaleTest {

	@Test
	void aPassWithNoScaleDrawsOverTheWholeScreen() {
		PassScale full = PassScale.FULL;

		assertThat(full.viewport(1920, 1080)).containsExactly(0, 0, 1920, 1080);
	}

	@Test
	void aSingleNumberScalesFromTheBottomLeftCorner() {
		PassScale quarter = PassScale.parse("0.25").orElseThrow();

		assertThat(quarter.viewport(1920, 1080)).containsExactly(0, 0, 480, 270);
	}

	@Test
	void twoMoreNumbersMoveTheRegionAsAFractionOfTheScreen() {
		PassScale moved = PassScale.parse("0.5 0.5 0.25").orElseThrow();

		assertThat(moved.viewport(1000, 800)).containsExactly(500, 200, 500, 400);
	}

	@Test
	void theSizeIsNeverZero() {
		PassScale tiny = PassScale.parse("0.001").orElseThrow();

		assertThat(tiny.viewport(100, 100)).containsExactly(0, 0, 1, 1);
	}

	@Test
	void whatIsNotAScaleIsRejected() {
		assertThat(PassScale.parse("")).isEmpty();
		assertThat(PassScale.parse("big")).isEmpty();
		assertThat(PassScale.parse("0")).isEmpty();
		assertThat(PassScale.parse("-0.5")).isEmpty();
		assertThat(PassScale.parse("2.0")).isEmpty();
		assertThat(PassScale.parse("NaN")).isEmpty();
		assertThat(PassScale.parse("0.5 0.1")).isEmpty();
		assertThat(PassScale.parse("0.5 0.1 0.2 0.3")).isEmpty();
		assertThat(PassScale.parse("0.5 2 0")).isEmpty();
	}

	@Test
	void aHugeNumberIsRefusedQuicklyInsteadOfTakingMinutes() {
		String hostile = "1".repeat(100_000) + "x";

		long start = System.nanoTime();
		var parsed = PassScale.parse(hostile);

		assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(2_000L);
		assertThat(parsed).isEmpty();
	}
}
