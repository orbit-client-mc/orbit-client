package me.hazch.pvpclient.network.diag;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.network.Connection;

/** Where {@link PingSampler} should ping on 1.8.9: the server of the current connection. Game thread. */
final class PingTargets {

	private PingTargets() {
	}

	/** Null in singleplayer, before a connection, or when its address is not a resolved internet one. */
	static PingSampler.Target current(Minecraft minecraft) {
		ClientPlayNetworkHandler handler = minecraft.getNetworkHandler();
		ServerListEntry entry = minecraft.getCurrentServerEntry();
		if (handler == null || entry == null || entry.ip == null) {
			return null;
		}
		Connection connection = handler.getConnection();
		if (connection.isLocal()) {
			return null;
		}
		SocketAddress address = connection.getAddress();
		if (!(address instanceof InetSocketAddress inet) || inet.isUnresolved()) {
			return null;
		}
		PingSampler.Target previous = PingSampler.target();
		if (previous != null && previous.address().equals(inet)) {
			return previous;
		}
		return new PingSampler.Target(inet, StatusPing.hostOf(entry.ip), StatusPing.PROTOCOL_1_8);
	}
}
