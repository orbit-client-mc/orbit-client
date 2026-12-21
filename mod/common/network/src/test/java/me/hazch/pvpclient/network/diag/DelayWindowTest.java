package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class DelayWindowTest {

	private static final long MS = TimeUnit.MILLISECONDS.toNanos(1);

	@Test
	void isUnknownWhenEmpty() {
		DelayWindow window = new DelayWindow();

		assertThat(window.medianMillis()).isNaN();
		assertThat(window.maxMillis()).isNaN();
	}

	@Test
	void reportsMedianAndMaximum() {
		DelayWindow window = new DelayWindow();
		for (long delay : new long[] {5, 1, 30, 2, 4}) {
			window.record(delay * MS);
		}

		assertThat(window.medianMillis()).isCloseTo(4.0, within(1e-9));
		assertThat(window.maxMillis()).isCloseTo(30.0, within(1e-9));
	}

	@Test
	void keepsOnlyTheMostRecentDelays() {
		DelayWindow window = new DelayWindow();
		window.record(500 * MS);
		for (int i = 0; i < DelayWindow.SIZE; i++) {
			window.record(3 * MS);
		}

		assertThat(window.maxMillis()).isCloseTo(3.0, within(1e-9));
	}

	@Test
	void clearEmptiesTheWindow() {
		DelayWindow window = new DelayWindow();
		window.record(7 * MS);

		window.clear();

		assertThat(window.medianMillis()).isNaN();
	}
}
