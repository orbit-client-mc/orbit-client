package me.hazch.pvpclient.core.log;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.Logger;

/**
 * Logs a warning at most once per interval and key. Rejected packets can arrive by the thousand, and
 * logging every one would turn a blocked attack into a disk-I/O stall. Keys must come from a small fixed
 * set (one per guard), never from packet data.
 */
public final class ThrottledLogger {

	private static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(10);

	private final Logger logger;
	private final long intervalNanos;
	private final LongSupplier clock;
	private final Map<String, Long> lastLogged = new ConcurrentHashMap<>();

	public ThrottledLogger(Logger logger) {
		this(logger, DEFAULT_INTERVAL, System::nanoTime);
	}

	ThrottledLogger(Logger logger, Duration interval, LongSupplier clock) {
		this.logger = Objects.requireNonNull(logger, "logger");
		this.intervalNanos = Objects.requireNonNull(interval, "interval").toNanos();
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	public void warn(String key, String message, Object... params) {
		if (shouldLog(key)) {
			logger.warn(message, params);
		}
	}

	boolean shouldLog(String key) {
		long now = clock.getAsLong();
		boolean[] allowed = {false};
		lastLogged.compute(key, (k, previous) -> {
			if (previous == null || now - previous >= intervalNanos) {
				allowed[0] = true;
				return now;
			}
			return previous;
		});
		return allowed[0];
	}
}
