package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.CommandSuggestionsS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tab-complete response: the suggestion count pre-sizes a String array; each string is at least one byte. */
@Mixin(CommandSuggestionsS2CPacket.class)
abstract class CommandSuggestionsS2CPacketMixin {

	@WrapOperation(
		method = "read",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I", ordinal = 0)
	)
	private int pvpclient$checkSuggestionCount(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), 1, buffer, "CommandSuggestions");
	}
}
