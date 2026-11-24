package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.render.HeldItemChange;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Re-equip only on a real item change (see {@link HeldItemChange}). */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	private ItemStack itemInHand;

	@Shadow
	private int selectedSlot;

	@WrapOperation(
		method = "tick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;isEqualForHoldAnimation(Lnet/minecraft/item/ItemStack;)Z")
	)
	private boolean pvpclient$ignoreDurabilityAndCount(ItemStack held, ItemStack selected, Operation<Boolean> original) {
		boolean reequip = HeldItemChange.requiresReequip(
			held.getItem() == selected.getItem(),
			selectedSlot == minecraft.player.inventory.selectedSlot,
			held.getItem() != null && held.getItem().isDamageable(),
			held.getMetadata() == selected.getMetadata()
		);
		if (!reequip) {
			// Keep rendering the current stack (new durability bar, glint) without the dip animation.
			itemInHand = selected;
		}
		return !reequip;
	}
}
