package me.hazch.pvpclient.core.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;

class ThrottledLoggerTest {

	private final AtomicLong clock = new AtomicLong();
	private final ThrottledLogger logger = new ThrottledLogger(LogManager.getLogger("test"), Duration.ofSeconds(10), clock::get);

	@Test
	void logsFirstOccurrenceThenSuppressesWithinInterval() {
		assertThat(logger.shouldLog("particles")).isTrue();

		clock.addAndGet(Duration.ofSeconds(9).toNanos());

		assertThat(logger.shouldLog("particles")).isFalse();
	}

	@Test
	void logsAgainOnceIntervalHasPassed() {
		logger.shouldLog("particles");

		clock.addAndGet(Duration.ofSeconds(10).toNanos());

		assertThat(logger.shouldLog("particles")).isTrue();
	}

	@Test
	void keysAreThrottledIndependently() {
		assertThat(logger.shouldLog("particles")).isTrue();
		assertThat(logger.shouldLog("explosion")).isTrue();
		assertThat(logger.shouldLog("particles")).isFalse();
	}
}
