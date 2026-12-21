package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QueueClockTest {

	@Test
	void givesEachPacketItsOwnWaitInQueueOrder() {
		QueueClock clock = new QueueClock();
		Object first = new Object();
		Object second = new Object();
		clock.queued(first, 100);
		clock.queued(second, 130);

		assertThat(clock.taken(first, 150)).isEqualTo(50);
		assertThat(clock.taken(second, 150)).isEqualTo(20);
	}

	@Test
	void isUnknownWhenNothingWasNoted() {
		QueueClock clock = new QueueClock();

		assertThat(clock.taken(new Object(), 10)).isEqualTo(QueueClock.UNKNOWN);
	}

	@Test
	void packetsQueuedWhileOffAreSkippedWithoutTakingTheNextOnesTime() {
		QueueClock clock = new QueueClock();
		Object queuedWhileOff = new Object();
		Object queuedWhileOn = new Object();
		clock.queued(queuedWhileOn, 100);

		assertThat(clock.taken(queuedWhileOff, 150)).isEqualTo(QueueClock.UNKNOWN);
		assertThat(clock.taken(queuedWhileOn, 160)).isEqualTo(60);
	}

	@Test
	void clearingWithPacketsPendingLeavesNothingToPairWith() {
		QueueClock clock = new QueueClock();
		Object pending = new Object();
		clock.queued(pending, 100);

		clock.clear();
		Object next = new Object();
		clock.queued(next, 200);

		assertThat(clock.taken(pending, 250)).isEqualTo(QueueClock.UNKNOWN);
		assertThat(clock.taken(next, 250)).isEqualTo(50);
		assertThat(clock.taken(new Object(), 250)).isEqualTo(QueueClock.UNKNOWN);
	}

	@Test
	void keepsEveryTimeWhenTheQueueOutgrowsItAndWrapsAround() {
		QueueClock clock = new QueueClock();
		int queued = 1000;
		Object warmUp = new Object();
		clock.queued(warmUp, 0);
		clock.taken(warmUp, 0);
		Object[] entries = new Object[queued];
		for (int i = 0; i < queued; i++) {
			entries[i] = new Object();
			clock.queued(entries[i], i);
		}

		for (int i = 0; i < queued; i++) {
			assertThat(clock.taken(entries[i], queued)).as("packet %d", i).isEqualTo(queued - i);
		}
		assertThat(clock.taken(new Object(), queued)).isEqualTo(QueueClock.UNKNOWN);
	}
}
