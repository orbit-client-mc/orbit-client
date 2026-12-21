package me.hazch.pvpclient.network.diag;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;

/** Tells {@link NetStats} what each play packet means for the measurements. Network thread. */
public final class NetPackets {

	private NetPackets() {
	}

	/** A play packet from the server has been decoded. */
	public static void onPacket(Object connectionId, Packet<?> packet, long nowNanos) {
		NetStats stats = NetStats.INSTANCE;
		stats.onPacket(connectionId);
		if (isEntityTracking(packet)) {
			stats.onEntityTracking(nowNanos);
		} else if (packet instanceof ClientboundSetTimePacket time) {
			stats.onWorldAge(time.gameTime(), nowNanos);
		}
	}

	/** Sent by the server's entity tracker, once per tick: the only reliable tick marker in the stream. */
	static boolean isEntityTracking(Packet<?> packet) {
		return packet instanceof ClientboundMoveEntityPacket || packet instanceof ClientboundEntityPositionSyncPacket
			|| packet instanceof ClientboundTeleportEntityPacket || packet instanceof ClientboundSetEntityMotionPacket;
	}
}
