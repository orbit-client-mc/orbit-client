package me.hazch.pvpclient.measure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MeasureSessionTest {

	private static final long MILLI = 1_000_000L;
	private static final long SECOND = 1_000 * MILLI;

	/** A game whose frames take 7 ms with the thing on and 8 ms with it off. */
	private static final class FakeTarget implements MeasureTarget {
		Boolean forced;
		int releases;
		long work;

		@Override
		public String label() {
			return "prueba";
		}

		@Override
		public void force(boolean isOn) {
			forced = isOn;
		}

		@Override
		public void release() {
			forced = null;
			releases++;
		}

		@Override
		public long activity() {
			return work;
		}

		long nextFrameNanos() {
			return Boolean.TRUE.equals(forced) ? 7 * MILLI : 8 * MILLI;
		}
	}

	private final FakeTarget target = new FakeTarget();
	private long now = 123 * SECOND;

	private MeasureSession session() {
		return new MeasureSession(target, new AbMeasurement(60 * SECOND, 2 * SECOND, 300 * MILLI, new Random(4)));
	}

	/** Renders one frame with whatever is forced, then tells the session that it ended. */
	private boolean render(MeasureSession session, boolean isCountable) {
		now += target.nextFrameNanos();
		target.work++;
		return session.frameEnd(now, isCountable);
	}

	@Test
	void eachFrameIsCountedForTheSideItWasDrawnWith() {
		MeasureSession session = session();

		while (!render(session, true)) {
			// until the measurement is over
		}
		AbReport report = session.report();

		assertThat(report.on().p99Ms()).isEqualTo(7.0);
		assertThat(report.off().medianMs()).isEqualTo(8.0);
		assertThat(report.pairsOnFaster()).isEqualTo(report.pairs()).isEqualTo(15);
	}

	@Test
	void timeSpentInAMenuOrAwayIsNotMeasured() {
		MeasureSession session = session();
		for (int i = 0; i < 500; i++) {
			render(session, true);
		}

		for (int i = 0; i < 100; i++) {
			now += SECOND;
			assertThat(session.frameEnd(now, false)).isFalse();
		}
		while (!render(session, true)) {
			// until the measurement is over
		}

		assertThat(session.report().on().p99Ms()).isEqualTo(7.0);
		assertThat(session.report().off().p99Ms()).isEqualTo(8.0);
		assertThat(session.report().pairs()).isEqualTo(15);
	}

	@Test
	void theTargetIsReleasedOnceItEnds() {
		MeasureSession session = session();
		assertThat(target.forced).isNotNull();

		while (!render(session, true)) {
			// until the measurement is over
		}

		assertThat(target.forced).isNull();
		assertThat(target.releases).isEqualTo(1);
	}

	@Test
	void cancellingReleasesTheTarget() {
		MeasureSession session = session();
		render(session, true);

		session.cancel();

		assertThat(target.forced).isNull();
		assertThat(target.releases).isEqualTo(1);
	}

	@Test
	void activityIsWhatTheTargetDidDuringTheMeasurement() {
		target.work = 1_000;
		MeasureSession session = session();

		render(session, true);
		render(session, true);

		assertThat(session.activity()).isEqualTo(2);
	}

	/** The target stays held while a menu is open, and what it does then says nothing about the measured frames. */
	@Test
	void workDoneWithAMenuOpenIsNotActivity() {
		MeasureSession session = session();
		render(session, true);

		for (int i = 0; i < 50; i++) {
			render(session, false);
		}
		render(session, true);

		assertThat(session.activity()).isEqualTo(2);
		assertThat(session.frames()).isEqualTo(2);
	}
}
