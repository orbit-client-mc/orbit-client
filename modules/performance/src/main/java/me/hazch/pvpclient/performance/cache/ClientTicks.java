package me.hazch.pvpclient.performance.cache;

/** Counts client ticks; the key for per-tick caches. Advanced at the start of {@code Minecraft#tick}. */
public final class ClientTicks {

	private static long current;

	private ClientTicks() {
	}

	public static void advance() {
		current++;
	}

	public static long current() {
		return current;
	}
}
