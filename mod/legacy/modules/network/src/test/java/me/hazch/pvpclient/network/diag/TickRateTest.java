package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class TickRateTest {

	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);

	@Test
	void isUnknownUntilSamplesSpanTwoSeconds() {
		TickRate rate = new TickRate();
		rate.sample(1000, 0);
		rate.sample(1020, SECOND);

		assertThat(rate.tps()).isNaN();

		rate.sample(1040, 2 * SECOND);

		assertThat(rate.tps()).isCloseTo(20.0, within(1e-9));
	}

	@Test
	void reportsALaggingServer() {
		TickRate rate = new TickRate();
		for (int i = 0; i <= 10; i++) {
			rate.sample(i * 15L, i * SECOND);
		}

		assertThat(rate.tps()).isCloseTo(15.0, within(1e-9));
	}

	@Test
	void onlyTheLastTenSecondsCount() {
		TickRate rate = new TickRate();
		long age = 0;
		for (int i = 0; i < 30; i++) {
			age += i < 15 ? 10 : 20;
			rate.sample(age, i * SECOND);
		}

		assertThat(rate.tps()).isCloseTo(20.0, within(1e-9));
	}

	@Test
	void startsOverWhenTheWorldAgeGoesBack() {
		TickRate rate = new TickRate();
		rate.sample(50_000, 0);
		rate.sample(50_020, SECOND);
		rate.sample(50_040, 2 * SECOND);
		rate.sample(100, 3 * SECOND);

		assertThat(rate.tps()).isNaN();
	}
}
