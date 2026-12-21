package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class TickJitterTest {

	private static final long MS = TimeUnit.MILLISECONDS.toNanos(1);

	@Test
	void isUnknownBeforeTwoBursts() {
		TickJitter jitter = new TickJitter();
		assertThat(jitter.millis()).isNaN();

		jitter.onPacket(0);
		jitter.onPacket(2 * MS);

		assertThat(jitter.millis()).isNaN();
	}

	@Test
	void staysZeroWhenBurstsArriveExactlyEveryTick() {
		TickJitter jitter = new TickJitter();
		for (int tick = 0; tick < 100; tick++) {
			long start = tick * 50 * MS;
			jitter.onPacket(start);
			jitter.onPacket(start + MS);
			jitter.onPacket(start + 3 * MS);
		}

		assertThat(jitter.millis()).isCloseTo(0.0, within(1e-9));
	}

	@Test
	void convergesToTheMeanDeviationFromTheTickGrid() {
		TickJitter jitter = new TickJitter();
		long time = 0;
		for (int tick = 0; tick < 400; tick++) {
			time += (tick % 2 == 0 ? 46 : 54) * MS;
			jitter.onPacket(time);
		}

		assertThat(jitter.millis()).isCloseTo(4.0, within(0.01));
	}

	@Test
	void skippedTicksCountAsWholeTicksNotAsJitter() {
		TickJitter jitter = new TickJitter();
		jitter.onPacket(0);
		jitter.onPacket(50 * MS);
		jitter.onPacket(150 * MS);
		jitter.onPacket(200 * MS);

		assertThat(jitter.millis()).isCloseTo(0.0, within(1e-9));
	}

	@Test
	void aSecondBurstInsideTheSameTickIsNotANewTick() {
		TickJitter jitter = new TickJitter();
		for (int tick = 0; tick < 50; tick++) {
			long start = tick * 50 * MS;
			jitter.onPacket(start);
			jitter.onPacket(start + 20 * MS);
		}

		assertThat(jitter.millis()).isCloseTo(0.0, within(1e-9));
	}

	@Test
	void ignoresLongSilences() {
		TickJitter jitter = new TickJitter();
		jitter.onPacket(0);
		jitter.onPacket(50 * MS);
		jitter.onPacket(50 * MS + 2_000 * MS + 23 * MS);

		assertThat(jitter.millis()).isCloseTo(0.0, within(1e-9));
	}

	@Test
	void resetForgetsThePreviousConnection() {
		TickJitter jitter = new TickJitter();
		jitter.onPacket(0);
		jitter.onPacket(70 * MS);
		assertThat(jitter.millis()).isPositive();

		jitter.reset();

		assertThat(jitter.millis()).isNaN();
	}
}
