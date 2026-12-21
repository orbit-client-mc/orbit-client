package me.hazch.pvpclient.network.diag;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Measures the real round trip to the current server every {@value #INTERVAL_SECONDS} s with {@link StatusPing},
 * only while the diagnostics overlay or the ping element is visible (so no extra connections otherwise). Shows the
 * median of the last {@value #KEEP} samples. The game thread picks the target (each client knows where its
 * connection goes); one daemon thread does the pinging.
 */
public final class PingSampler {

	static final int INTERVAL_SECONDS = 10;
	static final int KEEP = 5;
	private static final int TIMEOUT_MILLIS = 3000;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Network");

	private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "PvPClient ping");
		thread.setDaemon(true);
		return thread;
	});

	/**
	 * Where to ping.
	 *
	 * @param host     the server-list host, sent in the handshake
	 * @param protocol the protocol number of the asking client
	 */
	public record Target(InetSocketAddress address, String host, int protocol) {
	}

	private static volatile Target target;
	private static volatile boolean running;
	private static final long[] samples = new long[KEEP];
	private static int count;
	private static int next;
	private static Target sampledFor;
	private static volatile double medianMillis = Double.NaN;
	private static volatile boolean failing;

	private PingSampler() {
	}

	/** Game thread, once per tick: what to ping, null while nothing is wanted. */
	public static void tick(Target wanted) {
		target = wanted;
		if (wanted != null && !running) {
			running = true;
			EXECUTOR.execute(PingSampler::sampleLoop);
		}
	}

	/** The target pinged now, so the game thread can keep it while the address stays the same; null when none. */
	public static Target target() {
		return target;
	}

	/** Median round trip in milliseconds, or NaN if not measured yet. */
	public static double medianMillis() {
		return medianMillis;
	}

	public static boolean failing() {
		return failing;
	}

	/** Ping thread: one sample now, then again after the interval while a target is wanted. */
	private static void sampleLoop() {
		Target current = target;
		if (current == null) {
			running = false;
			return;
		}
		if (!current.equals(sampledFor)) {
			sampledFor = current;
			count = 0;
			next = 0;
			medianMillis = Double.NaN;
		}
		try {
			record(StatusPing.measure(current.address(), current.host(), current.protocol(), TIMEOUT_MILLIS));
			failing = false;
		} catch (IOException e) {
			if (!failing) {
				LOGGER.info("Ping to {} failed: {}", current.host(), e.toString());
			}
			failing = true;
		}
		EXECUTOR.schedule(PingSampler::sampleLoop, INTERVAL_SECONDS, TimeUnit.SECONDS);
	}

	private static void record(long nanos) {
		samples[next] = nanos;
		next = (next + 1) % KEEP;
		count = Math.min(count + 1, KEEP);
		long[] sorted = Arrays.copyOf(samples, count);
		Arrays.sort(sorted);
		medianMillis = sorted[count / 2] / (double) TimeUnit.MILLISECONDS.toNanos(1);
	}
}
