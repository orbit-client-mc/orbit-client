package me.hazch.pvpclient.security.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.packet.PacketCounts;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PacketByteBuf.class)
abstract class PacketByteBufMixin {

	/**
	 * An unknown item id produces an ItemStack whose item is null, which crashes the first renderer that
	 * touches it. The bytes are already consumed at RETURN, so dropping the stack keeps the stream aligned.
	 */
	@Inject(method = "readItem", at = @At("RETURN"), cancellable = true)
	private void pvpclient$dropUnknownItem(CallbackInfoReturnable<ItemStack> cir) {
		ItemStack stack = cir.getReturnValue();
		if (stack != null && stack.getItem() == null) {
			SecurityLog.rejected("item", "item stack with unknown item id");
			cir.setReturnValue(null);
		}
	}

	/** {@code readByteArray} allocates {@code new byte[readVarInt()]} before checking the data exists. */
	@WrapOperation(
		method = "readByteArray",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketByteBuf;readVarInt()I")
	)
	private int pvpclient$checkByteArrayLength(PacketByteBuf buffer, Operation<Integer> original) {
		return PacketCounts.require(original.call(buffer), 1, buffer, "byte array");
	}
}
