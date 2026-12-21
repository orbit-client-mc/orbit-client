package me.hazch.pvpclient.apollo;

import java.util.function.LongSupplier;

/** Limits how much of a server's traffic is processed: bursts up to a capacity, refilled at a steady rate. */
public final class MessageBudget {

	private static final double NANOS_PER_SECOND = 1.0e9;

	private final int capacity;
	private final double perNano;
	private final LongSupplier clock;
	private double available;
	private long refilledAt;

	public MessageBudget(int capacity, int perSecond, LongSupplier clock) {
		this.capacity = capacity;
		this.perNano = perSecond / NANOS_PER_SECOND;
		this.clock = clock;
		this.available = capacity;
		this.refilledAt = clock.getAsLong();
	}

	public boolean take() {
		return take(1);
	}

	/** Spends {@code cost} if that much is left; otherwise spends nothing. */
	public boolean take(int cost) {
		long now = clock.getAsLong();
		available = Math.min(capacity, available + (now - refilledAt) * perNano);
		refilledAt = now;
		// A hair under one still counts: the refill is worked out in floating point.
		if (available < cost - 1.0e-9) {
			return false;
		}
		available -= cost;
		return true;
	}
}
