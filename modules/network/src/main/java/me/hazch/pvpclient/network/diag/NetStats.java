package me.hazch.pvpclient.network.diag;

import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityMoveS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeS2CPacket;

/**
 * What the client can measure about its own server connection, without sending anything extra: arrival
 * jitter, server tick rate, packets per second (network thread) and how long a packet waits for the game
 * thread (render thread). Always collected; the cost is a timestamp per packet.
 */
public final class NetStats {

	public static final NetStats INSTANCE = new NetStats();

	private final TickJitter jitter = new TickJitter();
	private final TickRate tickRate = new TickRate();
	private final DelayWindow queueDelay = new DelayWindow();
	private volatile long packets;
	private volatile int connection;
	private volatile boolean resetQueue;

	private NetStats() {
	}

	/** Network thread: a play packet from the server has been decoded. */
	public void onPacket(Object connectionId, Packet<?> packet, long nowNanos) {
		int id = System.identityHashCode(connectionId);
		if (id != connection) {
			connection = id;
			jitter.reset();
			tickRate.reset();
			resetQueue = true;
		}
		packets++;
		if (isEntityTracking(packet)) {
			jitter.onPacket(nowNanos);
		} else if (packet instanceof WorldTimeS2CPacket time) {
			tickRate.sample(time.getTime(), nowNanos);
		}
	}

	/** Sent by the server's entity tracker, once per tick: the only reliable tick marker in the stream. */
	private static boolean isEntityTracking(Packet<?> packet) {
		return packet instanceof EntityMoveS2CPacket || packet instanceof EntityTeleportS2CPacket
			|| packet instanceof EntityVelocityS2CPacket;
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
