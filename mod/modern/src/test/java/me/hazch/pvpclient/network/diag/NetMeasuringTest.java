package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class NetMeasuringTest {

	@AfterEach
	void turnOff() {
		NetMeasuring.set(false);
	}

	@Test
	void turningOnDropsTimesNotedBeforeSoNoPacketGetsAStaleWait() {
		Object pending = new Object();
		QueueClock.INSTANCE.queued(pending, 0);

		NetMeasuring.set(true);

		assertThat(NetMeasuring.isActive()).isTrue();
		assertThat(QueueClock.INSTANCE.taken(pending, 1)).isEqualTo(QueueClock.UNKNOWN);
	}

	@Test
	void turningOffKeepsNoPacketAlive() {
		NetMeasuring.set(true);
		Object pending = new Object();
		QueueClock.INSTANCE.queued(pending, 0);

		NetMeasuring.set(false);

		assertThat(NetMeasuring.isActive()).isFalse();
		assertThat(QueueClock.INSTANCE.taken(pending, 1)).isEqualTo(QueueClock.UNKNOWN);
	}
}
