package me.hazch.pvpclient.network.diag;

import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityMoveS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTeleportS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeS2CPacket;

/** Tells {@link NetStats} what each 1.8.9 play packet means for the measurements. Network thread. */
public final class NetPackets {

	private NetPackets() {
	}

	/** A play packet from the server has been decoded. */
	public static void onPacket(Object connectionId, Packet<?> packet, long nowNanos) {
		NetStats stats = NetStats.INSTANCE;
		stats.onPacket(connectionId);
		if (isEntityTracking(packet)) {
			stats.onEntityTracking(nowNanos);
		} else if (packet instanceof WorldTimeS2CPacket time) {
			stats.onWorldAge(time.getTime(), nowNanos);
		}
	}

	/** Sent by the server's entity tracker, once per tick: the only reliable tick marker in the stream. */
	private static boolean isEntityTracking(Packet<?> packet) {
		return packet instanceof EntityMoveS2CPacket || packet instanceof EntityTeleportS2CPacket
			|| packet instanceof EntityVelocityS2CPacket;
	}
}
