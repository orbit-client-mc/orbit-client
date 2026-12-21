package me.hazch.pvpclient.network.diag;

/**
 * What the client can measure about its own server connection, without sending anything extra: arrival
 * jitter, server tick rate, packets per second (network thread) and how long a packet waits for the game
 * thread (render thread). Collected while the client feeds it; the cost is a timestamp per packet. Each client
 * tells it which packets mark a server tick and which carry the world age, since the packet classes differ between
 * versions.
 */
public final class NetStats {

	public static final NetStats INSTANCE = new NetStats();

	private final TickJitter jitter = new TickJitter();
	private final TickRate tickRate = new TickRate();
	private final DelayWindow queueDelay = new DelayWindow();
	private volatile long packets;
	private volatile int connection;
	private volatile boolean resetQueue;
	private volatile boolean startOver;

	NetStats() {
	}

	/**
	 * Network thread: a play packet from the server has been decoded. Call it first for every packet; a new
	 * connection starts the measurements over.
	 */
	public void onPacket(Object connectionId) {
		int id = System.identityHashCode(connectionId);
		if (id != connection || startOver) {
			startOver = false;
			connection = id;
			jitter.reset();
			tickRate.reset();
			resetQueue = true;
		}
		packets++;
	}

	/**
	 * Any thread: the next packet starts the measurements over, as a new connection does. For a client that stopped
	 * measuring for a while, whose numbers would otherwise span the gap. The reset itself runs on the network thread.
	 */
	public void startOver() {
		startOver = true;
	}

	/** Network thread: the packet was sent by the server's entity tracker, once per tick. */
	public void onEntityTracking(long nowNanos) {
		jitter.onPacket(nowNanos);
	}

	/** Network thread: the packet tells the world's age in ticks (sent once a second). */
	public void onWorldAge(long worldAge, long nowNanos) {
		tickRate.sample(worldAge, nowNanos);
	}

	/** Render thread: a packet handed over by the network thread is about to run. */
	public void onQueued(long waitedNanos) {
		if (resetQueue) {
			resetQueue = false;
			queueDelay.clear();
		}
		queueDelay.record(waitedNanos);
	}

	public long packets() {
		return packets;
	}

	public double jitterMillis() {
		return jitter.millis();
	}

	public double tps() {
		return tickRate.tps();
	}

	/** Render thread only. */
	public DelayWindow queueDelay() {
		return queueDelay;
	}
}
