package me.hazch.pvpclient.core.startup;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Where the time of one start went, written as a single log line once the title screen shows: the game's own log
 * only has whole seconds and no line for that moment. Times "after Java started" are the JVM's uptime, so they
 * include creating the Java process and reserving its memory. Filled on the starting thread only.
 */
public final class StartupTimes {

	private static final int SLOWEST_SHOWN = 5;
	private static final long NANOS_PER_MILLI = 1_000_000;

	private final Map<String, Long> moduleNanos = new LinkedHashMap<>();
	private long clientBeganMillis;
	private long clientNanos;

	/** How long a module took to initialize. */
	public void module(String id, long nanos) {
		moduleNanos.put(id, nanos);
	}

	/**
	 * @param beganMillis the JVM's uptime when the client began to load
	 * @param nanos       how long loading all of it took
	 */
	public void clientLoaded(long beganMillis, long nanos) {
		clientBeganMillis = beganMillis;
		clientNanos = nanos;
	}

	/** @param titleMillis the JVM's uptime when the title screen showed */
	public String report(long titleMillis) {
		String line = "Startup: title screen " + titleMillis + " ms after Java started; PvPClient began at "
			+ clientBeganMillis + " ms and loaded in " + clientNanos / NANOS_PER_MILLI + " ms";
		if (moduleNanos.isEmpty()) {
			return line;
		}
		return line + moduleNanos.entrySet().stream()
			.sorted(Map.Entry.<String, Long>comparingByValue().reversed())
			.limit(SLOWEST_SHOWN)
			.map(entry -> entry.getKey() + " " + entry.getValue() / NANOS_PER_MILLI + " ms")
			.collect(Collectors.joining(", ", "; slowest modules: ", ""));
	}
}
