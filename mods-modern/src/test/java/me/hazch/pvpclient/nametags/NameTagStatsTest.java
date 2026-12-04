package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class NameTagStatsTest {
	@Test
	void reportsAverageCostPerDrawnNameAndHitRate() {
		NameTagStats stats = new NameTagStats();
		stats.draw();
		stats.hit();
		stats.draw();
		stats.hit();
		stats.draw();
		stats.hit();
		stats.draw();
		stats.stored();
		stats.pass(8_000);

		assertThat(stats.microsPerDraw()).isCloseTo(2.0, within(1e-9));
		assertThat(stats.hitPercent()).isCloseTo(75.0, within(1e-9));
	}

	@Test
	void isZeroWhenNothingWasDrawn() {
		NameTagStats stats = new NameTagStats();
		stats.pass(5_000);

		assertThat(stats.microsPerDraw()).isEqualTo(0.0);
		assertThat(stats.hitPercent()).isEqualTo(0.0);
	}

	@Test
	void summaryShowsTheCountersIncludingVerification() {
		NameTagStats stats = new NameTagStats();
		stats.draw();
		stats.hit();
		stats.skipped();
		stats.verified(true);
		stats.verified(false);

		String summary = stats.summary();

		assertThat(summary.contains("dibujos=1")).as(summary).isTrue();
		assertThat(summary.contains("sin_cache=1")).as(summary).isTrue();
		assertThat(summary.contains("verificados=2")).as(summary).isTrue();
		assertThat(summary.contains("distintos=1")).as(summary).isTrue();
	}

	@Test
	void resetStartsAgain() {
		NameTagStats stats = new NameTagStats();
		stats.draw();
		stats.verified(false);

		stats.reset();

		assertThat(stats.draws()).isEqualTo(0);
		assertThat(stats.summary().contains("distintos=0")).isTrue();
	}
}
