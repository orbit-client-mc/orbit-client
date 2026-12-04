package me.hazch.pvpclient.measure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntToLongFunction;
import org.junit.jupiter.api.Test;

class AbMeasurementTest {

	private static final long MILLI = 1_000_000L;
	private static final long SECOND = 1_000 * MILLI;

	/** Sixty seconds in two-second stretches, skipping the first 300 ms after each change. */
	private static AbMeasurement standard(long seed) {
		return new AbMeasurement(60 * SECOND, 2 * SECOND, 300 * MILLI, new Random(seed));
	}

	/** Feeds frames until done; {@code onNanos} and {@code offNanos} give each frame's time from its number. */
	private static void run(AbMeasurement measurement, IntToLongFunction onNanos, IntToLongFunction offNanos) {
		for (int frame = 0; !measurement.isDone(); frame++) {
			measurement.frame(measurement.isOn() ? onNanos.applyAsLong(frame) : offNanos.applyAsLong(frame));
		}
	}

	@Test
	void everyPairHasOneStretchOnAndOneOffInEitherOrder() {
		AbMeasurement measurement = standard(7);
		List<Boolean> stretches = new ArrayList<>();
		long elapsed = 0;
		while (!measurement.isDone()) {
			if (elapsed % (2 * SECOND) == 0) {
				stretches.add(measurement.isOn());
			}
			measurement.frame(10 * MILLI);
			elapsed += 10 * MILLI;
		}

		assertThat(stretches).hasSize(30);
		for (int pair = 0; pair < 15; pair++) {
			assertThat(stretches.get(2 * pair)).isNotEqualTo(stretches.get(2 * pair + 1));
		}
		assertThat(List.of(stretches.get(0), stretches.get(2), stretches.get(4), stretches.get(6), stretches.get(8),
				stretches.get(10), stretches.get(12), stretches.get(14))).contains(true, false);
	}

	@Test
	void aSteadilyFasterSideIsReportedAsFaster() {
		AbMeasurement measurement = standard(1);

		run(measurement, frame -> 7 * MILLI, frame -> 8 * MILLI);
		AbReport report = measurement.report();

		assertThat(report.pairs()).isEqualTo(15);
		assertThat(report.pairsOnFaster()).isEqualTo(15);
		assertThat(report.medianDifferenceMs()).isEqualTo(-1.0, within(1e-9));
		assertThat(report.on().medianMs()).isEqualTo(7.0, within(1e-9));
		assertThat(report.off().medianMs()).isEqualTo(8.0, within(1e-9));
		assertThat(report.verdict()).isEqualTo(AbReport.Verdict.FASTER);
	}

	@Test
	void aSteadilySlowerSideIsReportedAsSlower() {
		AbMeasurement measurement = standard(1);

		run(measurement, frame -> 9 * MILLI, frame -> 8 * MILLI);

		assertThat(measurement.report().verdict()).isEqualTo(AbReport.Verdict.SLOWER);
	}

	@Test
	void noiseWithoutADirectionIsNotAResult() {
		AbMeasurement measurement = standard(3);
		Random noise = new Random(11);

		run(measurement, frame -> 8 * MILLI + noise.nextInt(2_000_000) - MILLI,
				frame -> 8 * MILLI + noise.nextInt(2_000_000) - MILLI);

		assertThat(measurement.report().verdict()).isEqualTo(AbReport.Verdict.NO_DIFFERENCE);
	}

	@Test
	void framesRightAfterAChangeAreNotCounted() {
		AbMeasurement measurement = standard(5);
		boolean[] last = {measurement.isOn()};
		long[] sinceChange = {0};

		// Every frame right after a change is huge; none of them may reach the report.
		while (!measurement.isDone()) {
			if (measurement.isOn() != last[0]) {
				last[0] = measurement.isOn();
				sinceChange[0] = 0;
			}
			long frame = sinceChange[0] < 200 * MILLI ? 100 * MILLI : 10 * MILLI;
			sinceChange[0] += frame;
			measurement.frame(frame);
		}

		assertThat(measurement.report().on().p99Ms()).isEqualTo(10.0, within(1e-9));
		assertThat(measurement.report().off().p99Ms()).isEqualTo(10.0, within(1e-9));
	}

	@Test
	void theSlowestFramesShowInTheNinetyNinthPercentile() {
		AbMeasurement measurement = standard(2);

		run(measurement, frame -> frame % 50 == 0 ? 30 * MILLI : 8 * MILLI, frame -> 8 * MILLI);

		assertThat(measurement.report().on().medianMs()).isEqualTo(8.0, within(1e-9));
		assertThat(measurement.report().on().p99Ms()).isEqualTo(30.0, within(1e-9));
		assertThat(measurement.report().off().p99Ms()).isEqualTo(8.0, within(1e-9));
	}

	@Test
	void tooFewPairsGiveNoVerdict() {
		AbMeasurement measurement = new AbMeasurement(12 * SECOND, 2 * SECOND, 300 * MILLI, new Random(1));

		run(measurement, frame -> 7 * MILLI, frame -> 8 * MILLI);

		assertThat(measurement.report().pairs()).isEqualTo(3);
		assertThat(measurement.report().verdict()).isEqualTo(AbReport.Verdict.NOT_ENOUGH);
	}

	@Test
	void stretchesWithAlmostNoFramesDoNotCountAsAPair() {
		AbMeasurement measurement = standard(1);

		run(measurement, frame -> 400 * MILLI, frame -> 400 * MILLI);

		assertThat(measurement.report().pairs()).isZero();
		assertThat(measurement.report().verdict()).isEqualTo(AbReport.Verdict.NOT_ENOUGH);
	}
}
