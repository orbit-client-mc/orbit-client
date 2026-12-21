package me.hazch.pvpclient.apollo;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What a server sent on one of Apollo's channels, as raw bytes for the client's own readers.
 *
 * @param data the bytes, or null when there were more than {@link #MAX_BYTES} and they were skipped unread
 * @param size how many bytes the server sent
 */
public record ApolloPayload(CustomPacketPayload.Type<CustomPacketPayload> type, byte[] data, int size)
		implements CustomPacketPayload {

	/** The largest message the readers take; anything larger is dropped before it is copied. */
	public static final int MAX_BYTES = ApolloJson.MAX_BYTES;

	public boolean isOversized() {
		return data == null;
	}
}
