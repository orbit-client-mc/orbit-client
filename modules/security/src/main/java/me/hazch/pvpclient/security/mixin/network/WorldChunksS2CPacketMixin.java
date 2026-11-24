package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.WorldChunksS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chunk bulk: vanilla pre-sizes three arrays from the chunk count, then allocates each chunk's data buffer
 * (up to ~196 KB) from its section mask before any data is read. Both the count and the running total of
 * declared data must fit in what is left of the packet.
 */
@Mixin(WorldChunksS2CPacket.class)
abstract class WorldChunksS2CPacketMixin {

	/** Per chunk header: x (int), z (int), section mask (short). */
	private static final int HEADER_BYTES_PER_CHUNK = 10;

	@Unique
	private long pvpclient$declaredDataBytes;

	@Inject(method = "read", at = @At("HEAD"))
	private void pvpclient$resetDeclaredData(PacketByteBuf buffer, CallbackInfo ci) {
		pvpclient$declaredDataBytes = 0;
	}

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I", ordinal = 0)
	)
	private int pvpclient$checkChunkCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), HEADER_BYTES_PER_CHUNK, buffer, "WorldChunks");
	}

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/packet/s2c/play/WorldChunkS2CPacket;findBufferSize(IZZ)I")
	)
	private int pvpclient$checkChunkDataSize(int sections, boolean light, boolean full, Operation<Integer> original,
		@Local(argsOnly = true) PacketByteBuf buffer) {
		int size = original.call(sections, light, full);
		pvpclient$declaredDataBytes += size;
		// Headers of the remaining chunks are still unread, so readableBytes() is an upper bound for the data.
		int declared = (int) Math.min(Integer.MAX_VALUE, pvpclient$declaredDataBytes);
		PacketCounts.require(declared, 1, buffer, "WorldChunks data");
		return size;
	}
}
