package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;

import org.junit.jupiter.api.Test;

class PingTargetsTest {

	private static final int PORT = 25565;

	@Test
	void handshakeNamesTheHostTheGameConnectedToNotTheListEntry() throws UnknownHostException {
		InetAddress resolved = InetAddress.getByAddress("b.example.net", new byte[] {(byte) 203, 0, 113, 5});

		assertThat(PingTargets.handshakeHost(new InetSocketAddress(resolved, PORT))).isEqualTo("b.example.net");
	}

	@Test
	void anAddressWithoutAHostNameIsSentAsItsNumberWithoutALookup() throws UnknownHostException {
		InetAddress literal = InetAddress.getByAddress(new byte[] {(byte) 203, 0, 113, 5});

		assertThat(PingTargets.handshakeHost(new InetSocketAddress(literal, PORT))).isEqualTo("203.0.113.5");
	}
}
