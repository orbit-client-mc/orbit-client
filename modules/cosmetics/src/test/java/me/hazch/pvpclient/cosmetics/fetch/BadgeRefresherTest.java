package me.hazch.pvpclient.cosmetics.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

class BadgeRefresherTest {

	/** Holds scheduled work instead of running it on a clock. */
	private static final class ManualScheduler implements BadgeRefresher.Scheduler {

		private final List<Pending> pending = new ArrayList<>();

		private record Pending(Runnable task, Duration delay) {
		}

		@Override
		public Runnable schedule(Runnable task, Duration delay) {
			Pending entry = new Pending(task, delay);
			pending.add(entry);
			return () -> pending.remove(entry);
		}

		Duration runNext() {
			Pending next = pending.remove(0);
			next.task().run();
			return next.delay();
		}
	}

	private final ManualScheduler scheduler = new ManualScheduler();
	private final AtomicBoolean isEnabled = new AtomicBoolean(true);
	private final AtomicBoolean succeeds = new AtomicBoolean(true);
	private final List<Boolean> attempts = new ArrayList<>();
	private final BadgeRefresher refresher = new BadgeRefresher(scheduler, isEnabled::get, () -> {
		attempts.add(succeeds.get());
		return succeeds.get();
	});

	@Test
	void theFirstTickAsksAtOnceAndLaterTicksDoNot() {
		refresher.tick();
		refresher.tick();

		assertThat(scheduler.pending).hasSize(1);
		assertThat(scheduler.runNext()).isEqualTo(Duration.ZERO);
		assertThat(attempts).hasSize(1);
	}

	@Test
	void afterASuccessItAsksAgainInSixHours() {
		refresher.tick();
		scheduler.runNext();

		assertThat(scheduler.pending).singleElement().extracting(ManualScheduler.Pending::delay)
			.isEqualTo(Duration.ofHours(6));
	}

	@Test
	void failuresWaitLongerEachTimeUpToSixHoursAndASuccessStartsOver() {
		succeeds.set(false);
		refresher.tick();
		scheduler.runNext();
		List<Duration> waits = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			waits.add(scheduler.runNext());
		}
		assertThat(waits).containsExactly(Duration.ofMinutes(30), Duration.ofHours(1), Duration.ofHours(2),
			Duration.ofHours(4), Duration.ofHours(6));

		succeeds.set(true);
		scheduler.runNext();
		succeeds.set(false);
		scheduler.runNext();
		assertThat(scheduler.runNext()).isEqualTo(Duration.ofMinutes(30));
	}

	@Test
	void switchedOffNothingIsAsked() {
		isEnabled.set(false);

		refresher.tick();

		assertThat(scheduler.pending).isEmpty();
	}

	@Test
	void switchingOffCancelsAndSwitchingOnAsksAgain() {
		refresher.tick();
		isEnabled.set(false);
		refresher.tick();
		assertThat(scheduler.pending).isEmpty();

		isEnabled.set(true);
		refresher.tick();

		assertThat(scheduler.pending).singleElement().extracting(ManualScheduler.Pending::delay).isEqualTo(Duration.ZERO);
	}

	@Test
	void workThatRunsAfterSwitchingOffAsksNothing() {
		refresher.tick();
		ManualScheduler.Pending late = scheduler.pending.get(0);
		isEnabled.set(false);

		late.task().run();

		assertThat(attempts).isEmpty();
	}
}
