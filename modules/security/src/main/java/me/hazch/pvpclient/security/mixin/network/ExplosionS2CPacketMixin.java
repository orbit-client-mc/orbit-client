package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The block-count prefix pre-sizes an ArrayList: {@code Integer.MAX_VALUE} is an instant OutOfMemoryError. */
@Mixin(ExplosionS2CPacket.class)
abstract class ExplosionS2CPacketMixin {

	/** Each affected block is encoded as three signed bytes relative to the centre. */
	private static final int BYTES_PER_BLOCK = 3;

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readInt()I", remap = false)
	)
	private int pvpclient$checkBlockCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), BYTES_PER_BLOCK, buffer, "Explosion");
	}
}
