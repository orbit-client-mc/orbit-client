package me.hazch.pvpclient.security.packet;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.guard.PacketLimits;

/**
 * Validates element counts read from packets before vanilla allocates arrays of that size. Throwing a
 * {@link DecoderException} makes the connection close with an error instead of the client running out of
 * memory. (Lives outside the mixin package because mixin classes cannot be referenced directly.)
 */
public final class PacketCounts {

	private PacketCounts() {
	}

	public static int require(int count, int minBytesPerElement, ByteBuf buffer, String packet) {
		if (!PacketLimits.fits(count, minBytesPerElement, buffer.readableBytes())) {
			SecurityLog.rejected("packet-size", "{} declares {} elements but only {} bytes remain", packet, count, buffer.readableBytes());
			throw new DecoderException(packet + " element count " + count + " exceeds packet size");
		}
		return count;
	}
}
