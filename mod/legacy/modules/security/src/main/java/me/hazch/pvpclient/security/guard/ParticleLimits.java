package me.hazch.pvpclient.security.guard;

/** Caps the particle count of a single particle packet; vanilla loops up to {@code 2^31-1} times. */
public final class ParticleLimits {

	/** Far above anything a real server sends in one packet (vanilla /particle effects use tens to hundreds). */
	public static final int MAX_COUNT = 1_000;

	private ParticleLimits() {
	}

	public static int clampCount(int count) {
		return Math.min(count, MAX_COUNT);
	}
}
