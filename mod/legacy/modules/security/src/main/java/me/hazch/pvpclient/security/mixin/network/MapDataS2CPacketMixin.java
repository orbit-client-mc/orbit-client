package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.MapDataS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Map update: the second VarInt (after the map id) is the decoration count; each decoration is 3 bytes. */
@Mixin(MapDataS2CPacket.class)
abstract class MapDataS2CPacketMixin {

	private static final int BYTES_PER_DECORATION = 3;

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I", ordinal = 1)
	)
	private int pvpclient$checkDecorationCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), BYTES_PER_DECORATION, buffer, "MapData");
	}
}
