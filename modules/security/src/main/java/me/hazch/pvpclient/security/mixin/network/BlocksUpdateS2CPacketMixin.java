package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.BlocksUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Multi-block change: the update count pre-sizes an array. Each update is a short plus a VarInt. */
@Mixin(BlocksUpdateS2CPacket.class)
abstract class BlocksUpdateS2CPacketMixin {

	private static final int MIN_BYTES_PER_UPDATE = 3;

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I", ordinal = 0)
	)
	private int pvpclient$checkUpdateCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), MIN_BYTES_PER_UPDATE, buffer, "BlocksUpdate");
	}
}
