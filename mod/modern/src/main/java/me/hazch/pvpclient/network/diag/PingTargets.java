package me.hazch.pvpclient.network.diag;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;

/** Where {@link PingSampler} should ping: the server of the current connection. Game thread. */
final class PingTargets {

	private PingTargets() {
	}

	/** Null in singleplayer, before a connection, or when its address is not a resolved internet one. */
	static PingSampler.Target current(Minecraft minecraft) {
		ClientPacketListener listener = minecraft.getConnection();
		if (listener == null) {
			return null;
		}
		Connection connection = listener.getConnection();
		if (connection.isMemoryConnection()) {
			return null;
		}
		SocketAddress address = connection.getRemoteAddress();
		if (!(address instanceof InetSocketAddress inet) || inet.isUnresolved()) {
			return null;
		}
		PingSampler.Target previous = PingSampler.target();
		if (previous != null && previous.address().equals(inet)) {
			return previous;
		}
		return new PingSampler.Target(inet, handshakeHost(inet), SharedConstants.getProtocolVersion());
	}

	/**
	 * The host the game itself connected to, as its handshake named it. The server list entry may name another one:
	 * after a transfer, or behind an SRV record. {@code getHostString} never looks the address up again.
	 */
	static String handshakeHost(InetSocketAddress connected) {
		return connected.getHostString();
	}
}
