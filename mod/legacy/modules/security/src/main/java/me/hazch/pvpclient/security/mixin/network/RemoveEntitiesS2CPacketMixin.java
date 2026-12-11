package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.RemoveEntitiesS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Destroy-entities: the count pre-sizes an int array (ordinal 0; later VarInts are the ids themselves). */
@Mixin(RemoveEntitiesS2CPacket.class)
abstract class RemoveEntitiesS2CPacketMixin {

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I", ordinal = 0)
	)
	private int pvpclient$checkIdCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), 1, buffer, "RemoveEntities");
	}
}
