package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class StatusPingTest {

	private static final int TIMEOUT_MILLIS = 2000;
	/** Any number other than 1.8's, to see that the one passed in is the one sent. */
	private static final int MODERN_PROTOCOL = 775;

	@Test
	void varIntsRoundTrip() throws IOException {
		for (int value : new int[] {0, 1, 127, 128, 255, 25565, 2097151, Integer.MAX_VALUE, -1}) {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			StatusPing.writeVarInt(bytes, value);

			assertThat(StatusPing.readVarInt(new ByteArrayInputStream(bytes.toByteArray()))).isEqualTo(value);
		}
	}

	@Test
	void rejectsVarIntsLongerThanFiveBytes() {
		byte[] endless = {(byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x01};

		assertThatThrownBy(() -> StatusPing.readVarInt(new ByteArrayInputStream(endless)))
			.isInstanceOf(IOException.class);
	}

	@Test
	void handshakeAsksForTheStatusStateWithTheGivenProtocol() throws IOException {
		DataInputStream in = new DataInputStream(new ByteArrayInputStream(
			StatusPing.handshake("mc.example.net", 25565, StatusPing.PROTOCOL_1_8)));

		assertThat(StatusPing.readVarInt(in)).isZero();
		assertThat(StatusPing.readVarInt(in)).isEqualTo(47);
		byte[] host = new byte[StatusPing.readVarInt(in)];
		in.readFully(host);
		assertThat(new String(host, StandardCharsets.UTF_8)).isEqualTo("mc.example.net");
		assertThat(in.readUnsignedShort()).isEqualTo(25565);
		assertThat(StatusPing.readVarInt(in)).isEqualTo(1);
	}

	@Test
	void rejectsOversizedFrames() throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		StatusPing.writeVarInt(bytes, StatusPing.MAX_FRAME + 1);

		assertThatThrownBy(() -> StatusPing.expectPacket(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), 0))
			.isInstanceOf(IOException.class);
	}

	@Test
	void hostOfDropsThePortOnly() {
		assertThat(StatusPing.hostOf("mc.hypixel.net")).isEqualTo("mc.hypixel.net");
		assertThat(StatusPing.hostOf(" mc.hypixel.net:25565 ")).isEqualTo("mc.hypixel.net");
		assertThat(StatusPing.hostOf("2001:db8::1")).isEqualTo("2001:db8::1");
	}

	@Test
	void measuresTheRoundTripAgainstAStatusServer() throws Exception {
		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			CompletableFuture<String> handshake = CompletableFuture.supplyAsync(() -> serveOnce(server));

			long nanos = StatusPing.measure(new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getLocalPort()),
				"mc.example.net", MODERN_PROTOCOL, TIMEOUT_MILLIS);

			assertThat(nanos).isPositive().isLessThan(TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS));
			assertThat(handshake.get(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isEqualTo(MODERN_PROTOCOL + " mc.example.net");
		}
	}

	/** A minimal status server: handshake, status request → JSON, ping → same payload. Returns "protocol host". */
	private static String serveOnce(ServerSocket server) {
		try (Socket client = server.accept()) {
			DataInputStream in = new DataInputStream(client.getInputStream());
			DataOutputStream out = new DataOutputStream(client.getOutputStream());

			DataInputStream handshake = StatusPing.expectPacket(in, 0x00);
			int protocol = StatusPing.readVarInt(handshake);
			byte[] host = new byte[StatusPing.readVarInt(handshake)];
			handshake.readFully(host);
			StatusPing.expectPacket(in, 0x00);

			ByteArrayOutputStream status = new ByteArrayOutputStream();
			StatusPing.writeVarInt(status, 0x00);
			byte[] json = "{\"version\":{\"name\":\"1.8.9\",\"protocol\":47}}".getBytes(StandardCharsets.UTF_8);
			StatusPing.writeVarInt(status, json.length);
			status.write(json);
			StatusPing.writeFrame(out, status.toByteArray());
			out.flush();

			long payload = StatusPing.expectPacket(in, 0x01).readLong();
			StatusPing.writeFrame(out, StatusPing.ping(payload));
			out.flush();
			return protocol + " " + new String(host, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
