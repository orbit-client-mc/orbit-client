package me.hazch.pvpclient.performance.sound;

import java.lang.reflect.Field;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import paulscode.sound.SoundSystem;

/**
 * The sound engine's restart on a resource reload, off the render thread. Vanilla restarts it so no sound of the old packs
 * stays cached, and its shutdown waits at least 100 ms for its command thread and then closes OpenAL: about half a second
 * of frozen game on every pack change, even to the default pack. Here the render thread only stops the sounds and marks the
 * engine as not started (vanilla's own state between a shutdown and the start finishing, in which nothing plays); the old
 * sound system's shutdown and the new start run on one background thread, one restart at a time. A reload while a restart
 * is still running waits for it, so two sound systems never overlap.
 */
public final class SoundRestarts {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Sound");
	private static final long WAIT_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);
	private static final long POLL_MILLIS = 5;
	private static final long IDLE_SECONDS = 30;
	private static final ExecutorService RESTARTER = restarter();

	private static volatile boolean pending;
	private static volatile boolean shuttingDown;

	private SoundRestarts() {
	}

	/** Blocks until the restart in flight, if any, has started its new sound system (or given up). */
	public static void awaitIdle() {
		await(() -> !pending);
	}

	/** The game is closing: a restart still in flight shuts the old system down but starts no new one. */
	public static void shutDown() {
		shuttingDown = true;
	}

	/**
	 * Shuts {@code old} down and then starts the engine again, in the background.
	 *
	 * @param start   vanilla's start, which itself loads the sound system on its own thread
	 * @param started whether that start has finished
	 */
	public static void restart(SoundSystem old, Runnable start, BooleanSupplier started) {
		pending = true;
		try {
			RESTARTER.execute(() -> run(old, start, started));
		} catch (RuntimeException rejected) {
			pending = false;
			throw rejected;
		}
	}

	private static void run(SoundSystem old, Runnable start, BooleanSupplier started) {
		try {
			old.cleanup();
			if (!shuttingDown) {
				start.run();
				await(started);
			}
		} catch (RuntimeException e) {
			LOGGER.error("Sound engine restart failed", e);
		} finally {
			pending = false;
		}
	}

	private static void await(BooleanSupplier condition) {
		long deadline = System.nanoTime() + WAIT_TIMEOUT_NANOS;
		while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
			try {
				Thread.sleep(POLL_MILLIS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	/**
	 * The engine's sound system field. Its declared type is vanilla's private subclass of {@link SoundSystem}, which mixin
	 * code outside its package cannot name, so it is found by type: the only field of that kind.
	 */
	public static SoundSystem system(Object engine) {
		for (Field field : engine.getClass().getDeclaredFields()) {
			if (SoundSystem.class.isAssignableFrom(field.getType())) {
				try {
					field.setAccessible(true);
					return (SoundSystem) field.get(engine);
				} catch (ReflectiveOperationException | RuntimeException e) {
					LOGGER.warn("Cannot read the sound system, restarting it the vanilla way", e);
					return null;
				}
			}
		}
		return null;
	}

	private static ExecutorService restarter() {
		ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, IDLE_SECONDS, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
			task -> {
				Thread thread = new Thread(task, "PvPClient sound restart");
				thread.setDaemon(true);
				return thread;
			});
		executor.allowCoreThreadTimeOut(true);
		return executor;
	}
}
