package me.hazch.pvpclient.cosmetics.fetch;

import java.time.Duration;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * When to ask for the list: at once when badges are switched on (also on the first tick), every six hours after a
 * success, and after a failure in half an hour, doubling up to six. Switched off, nothing is asked, since asking
 * shows the host the player's address.
 */
public final class BadgeRefresher {

	/** Runs work later on a background thread. */
	@FunctionalInterface
	public interface Scheduler {
		/** @return what cancels the work if it has not run */
		Runnable schedule(Runnable task, Duration delay);
	}

	private static final Duration INTERVAL = Duration.ofHours(6);
	private static final Duration FIRST_RETRY = Duration.ofMinutes(30);

	private final Scheduler scheduler;
	private final BooleanSupplier isEnabled;
	private final BooleanSupplier attempt;
	private boolean wasEnabled;
	private Runnable cancelPending = () -> { };
	private Duration retry = FIRST_RETRY;
	/** Which run of "switched on" the scheduled work belongs to, so old work never starts a second chain. */
	private int generation;

	/** @param attempt asks for the list once and says whether that worked; it must not throw */
	public BadgeRefresher(Scheduler scheduler, BooleanSupplier isEnabled, BooleanSupplier attempt) {
		this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
		this.isEnabled = Objects.requireNonNull(isEnabled, "isEnabled");
		this.attempt = Objects.requireNonNull(attempt, "attempt");
	}

	/** Once per client tick; only a change of the switch does anything. */
	public void tick() {
		boolean enabled = isEnabled.getAsBoolean();
		if (enabled == wasEnabled) {
			return;
		}
		synchronized (this) {
			wasEnabled = enabled;
			generation++;
			cancelPending.run();
			cancelPending = () -> { };
			if (enabled) {
				retry = FIRST_RETRY;
				schedule(Duration.ZERO, generation);
			}
		}
	}

	private void schedule(Duration delay, int owner) {
		cancelPending = scheduler.schedule(() -> run(owner), delay);
	}

	private void run(int owner) {
		if (!isEnabled.getAsBoolean()) {
			return;
		}
		// Outside the lock: a slow download must never make a tick wait.
		boolean succeeded = attempt.getAsBoolean();
		synchronized (this) {
			if (owner == generation) {
				schedule(nextDelay(succeeded), owner);
			}
		}
	}

	private Duration nextDelay(boolean succeeded) {
		if (succeeded) {
			retry = FIRST_RETRY;
			return INTERVAL;
		}
		Duration delay = retry;
		Duration doubled = retry.multipliedBy(2);
		retry = doubled.compareTo(INTERVAL) > 0 ? INTERVAL : doubled;
		return delay;
	}
}
