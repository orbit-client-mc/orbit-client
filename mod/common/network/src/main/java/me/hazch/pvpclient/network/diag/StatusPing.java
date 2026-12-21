package me.hazch.pvpclient.network.diag;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Round-trip time to a server with the server-list protocol (the same exchange the multiplayer screen makes):
 * handshake into the status state, status request, then a ping whose pong is timed. It runs on its own short
 * connection, so the game connection's packets are untouched. Blocking; call it off the game thread. The status
 * exchange is the same in every version; only the protocol number in the handshake tells the server which client
 * asks.
 */
public final class StatusPing {

	/** The protocol number of 1.8.x clients. */
	public static final int PROTOCOL_1_8 = 47;
	static final int STATE_STATUS = 1;
	static final int PACKET_STATUS = 0x00;
	static final int PACKET_PING = 0x01;
	/** Status responses carry a favicon of a few tens of KiB; anything far beyond is not a real server. */
	static final int MAX_FRAME = 1 << 20;
	private static final int MAX_VARINT_BYTES = 5;

	private StatusPing() {
	}

	/**
	 * Nanoseconds between sending the ping and reading its pong.
	 *
	 * @param protocol the protocol number of the asking client, sent in the handshake
	 */
	public static long measure(InetSocketAddress address, String handshakeHost, int protocol, int timeoutMillis)
			throws IOException {
		try (Socket socket = new Socket()) {
			socket.setTcpNoDelay(true);
			socket.setSoTimeout(timeoutMillis);
			socket.connect(address, timeoutMillis);
			DataOutputStream out = new DataOutputStream(socket.getOutputStream());
			DataInputStream in = new DataInputStream(socket.getInputStream());

			writeFrame(out, handshake(handshakeHost, address.getPort(), protocol));
			writeFrame(out, new byte[] {PACKET_STATUS});
			out.flush();
			expectPacket(in, PACKET_STATUS);

			long payload = System.nanoTime();
			writeFrame(out, ping(payload));
			out.flush();
			long sent = System.nanoTime();
			DataInputStream pong = expectPacket(in, PACKET_PING);
			long received = System.nanoTime();
			if (pong.readLong() != payload) {
				throw new IOException("Pong does not match the ping");
			}
			return received - sent;
		}
	}

	static byte[] handshake(String host, int port, int protocol) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream data = new DataOutputStream(bytes);
		writeVarInt(data, 0x00);
		writeVarInt(data, protocol);
		byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
		writeVarInt(data, hostBytes.length);
		data.write(hostBytes);
		data.writeShort(port);
		writeVarInt(data, STATE_STATUS);
		return bytes.toByteArray();
	}

	static byte[] ping(long payload) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		DataOutputStream data = new DataOutputStream(bytes);
		writeVarInt(data, PACKET_PING);
		data.writeLong(payload);
		return bytes.toByteArray();
	}

	static void writeFrame(OutputStream out, byte[] packet) throws IOException {
		writeVarInt(out, packet.length);
		out.write(packet);
	}

	/** Reads one frame and returns its body after the packet id, which must be {@code expectedId}. */
	static DataInputStream expectPacket(DataInputStream in, int expectedId) throws IOException {
		int length = readVarInt(in);
		if (length <= 0 || length > MAX_FRAME) {
			throw new IOException("Bad frame length " + length);
		}
		byte[] frame = new byte[length];
		in.readFully(frame);
		DataInputStream body = new DataInputStream(new ByteArrayInputStream(frame));
		int id = readVarInt(body);
		if (id != expectedId) {
			throw new IOException("Expected packet " + expectedId + ", got " + id);
		}
		return body;
	}

	static void writeVarInt(OutputStream out, int value) throws IOException {
		int remaining = value;
		while ((remaining & ~0x7F) != 0) {
			out.write((remaining & 0x7F) | 0x80);
			remaining >>>= 7;
		}
		out.write(remaining);
	}

	static int readVarInt(InputStream in) throws IOException {
		int value = 0;
		for (int i = 0; i < MAX_VARINT_BYTES; i++) {
			int b = in.read();
			if (b < 0) {
				throw new IOException("Connection closed inside a VarInt");
			}
			value |= (b & 0x7F) << (7 * i);
			if ((b & 0x80) == 0) {
				return value;
			}
		}
		throw new IOException("VarInt too long");
	}

	/** The host part of a server-list address ("mc.hypixel.net:25565" → "mc.hypixel.net"; IPv6 kept whole). */
	public static String hostOf(String serverListAddress) {
		String address = serverListAddress.trim();
		int colon = address.lastIndexOf(':');
		if (colon > 0 && address.indexOf(':') == colon && address.substring(colon + 1).chars().allMatch(Character::isDigit)) {
			return address.substring(0, colon);
		}
		return address;
	}
}
