package me.hazch.pvpclient.apollo;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.Identifier;

/**
 * Apollo's two channels on 26.x. Their payload types are known to the game from the start, which announces nothing:
 * Fabric only lists channels that have a receiver. The receivers are added to one connection at a time, on the
 * servers the player turned Apollo on for, and that is when Fabric sends {@code minecraft:register} for them (and
 * {@code minecraft:unregister} when they are taken away). No global receiver is ever registered, so the channels
 * never go out in the configuration phase or to any other server.
 */
final class ApolloChannels {

	/** Registering this one is how servers detect Apollo; the official plugin then sends protobuf on it. */
	static final CustomPacketPayload.Type<CustomPacketPayload> PROTOBUF =
		new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("lunar", "apollo"));
	static final CustomPacketPayload.Type<CustomPacketPayload> JSON =
		new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("apollo", "json"));

	/**
	 * Decoding runs on the network thread for every server. Until the client listens, the bytes are skipped and the
	 * game sees a discarded payload, which it drops without a word.
	 */
	private static volatile boolean isListening;

	private ApolloChannels() {
	}

	static void install() {
		PayloadTypeRegistry.clientboundPlay().register(PROTOBUF, codec(PROTOBUF));
		PayloadTypeRegistry.clientboundPlay().register(JSON, codec(JSON));
	}

	/** Adds the receivers to the current connection, which tells its server. */
	static void listen(ClientPlayNetworking.PlayPayloadHandler<CustomPacketPayload> handler) {
		isListening = true;
		ClientPlayNetworking.registerReceiver(PROTOBUF, handler);
		ClientPlayNetworking.registerReceiver(JSON, handler);
	}

	/** Takes the receivers off the current connection, which tells its server. */
	static void stopListening() {
		isListening = false;
		ClientPlayNetworking.unregisterReceiver(PROTOBUF.id());
		ClientPlayNetworking.unregisterReceiver(JSON.id());
	}

	/** The connection ended: there is nothing to tell anyone. */
	static void forget() {
		isListening = false;
	}

	/**
	 * Takes every byte left, never more than {@link ApolloPayload#MAX_BYTES} into memory, and never throws: a
	 * decoding error would drop the player's connection, and a bad message only has to be ignored.
	 */
	static StreamCodec<FriendlyByteBuf, CustomPacketPayload> codec(CustomPacketPayload.Type<CustomPacketPayload> type) {
		return CustomPacketPayload.codec((payload, buf) -> write(payload, buf), buf -> read(type, buf, isListening));
	}

	static CustomPacketPayload read(CustomPacketPayload.Type<CustomPacketPayload> type, FriendlyByteBuf buf,
			boolean listening) {
		int size = buf.readableBytes();
		if (!listening) {
			buf.skipBytes(size);
			return new DiscardedPayload(type.id());
		}
		if (size > ApolloPayload.MAX_BYTES) {
			buf.skipBytes(size);
			return new ApolloPayload(type, null, size);
		}
		byte[] data = new byte[size];
		buf.readBytes(data);
		return new ApolloPayload(type, data, size);
	}

	/** Only for completeness: the client never sends on these channels. */
	private static void write(CustomPacketPayload payload, FriendlyByteBuf buf) {
		if (payload instanceof ApolloPayload apollo && apollo.data() != null) {
			buf.writeBytes(apollo.data());
		}
	}
}
