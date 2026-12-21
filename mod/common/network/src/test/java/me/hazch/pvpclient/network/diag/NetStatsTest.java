package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class NetStatsTest {

	private static final long MS = TimeUnit.MILLISECONDS.toNanos(1);
	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final int TICKS_PER_SECOND = 20;

	@Test
	void countsEveryPacket() {
		NetStats stats = new NetStats();
		Object connection = new Object();

		for (int i = 0; i < 3; i++) {
			stats.onPacket(connection);
		}

		assertThat(stats.packets()).isEqualTo(3);
	}

	@Test
	void measuresTheServerTickRateFromTheWorldAge() {
		NetStats stats = new NetStats();
		Object connection = new Object();

		for (int second = 0; second <= 3; second++) {
			stats.onPacket(connection);
			stats.onWorldAge(second * (long) TICKS_PER_SECOND, second * SECOND);
		}

		assertThat(stats.tps()).isCloseTo(TICKS_PER_SECOND, within(1e-9));
	}

	@Test
	void aNewConnectionStartsTheMeasurementsOver() {
		NetStats stats = new NetStats();
		Object first = new Object();
		for (int second = 0; second <= 3; second++) {
			stats.onPacket(first);
			stats.onWorldAge(second * (long) TICKS_PER_SECOND, second * SECOND);
			stats.onEntityTracking(second * SECOND);
		}
		stats.onQueued(5 * MS);

		stats.onPacket(new Object());
		stats.onQueued(2 * MS);

		assertThat(stats.tps()).isNaN();
		assertThat(stats.jitterMillis()).isNaN();
		assertThat(stats.queueDelay().maxMillis()).isCloseTo(2.0, within(1e-9));
	}

	@Test
	void startingOverForgetsWhatCameBeforeOnTheSameConnection() {
		NetStats stats = new NetStats();
		Object connection = new Object();
		for (int second = 0; second <= 3; second++) {
			stats.onPacket(connection);
			stats.onWorldAge(second * (long) TICKS_PER_SECOND, second * SECOND);
			stats.onEntityTracking(second * SECOND);
		}
		stats.onQueued(5 * MS);

		stats.startOver();
		stats.onPacket(connection);
		stats.onQueued(2 * MS);

		assertThat(stats.tps()).isNaN();
		assertThat(stats.jitterMillis()).isNaN();
		assertThat(stats.queueDelay().maxMillis()).isCloseTo(2.0, within(1e-9));
	}
}
