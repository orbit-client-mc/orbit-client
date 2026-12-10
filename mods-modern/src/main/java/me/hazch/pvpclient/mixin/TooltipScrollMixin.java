package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.hazch.pvpclient.visual.HoveredItem;
import me.hazch.pvpclient.visual.LongTooltips;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The wheel over an item moves its tooltip, after the game's own uses of it (choosing inside a bundle). */
@Mixin(AbstractContainerScreen.class)
abstract class TooltipScrollMixin {
	@Shadow
	protected Slot hoveredSlot;

	@Shadow
	@Final
	protected AbstractContainerMenu menu;

	@Inject(method = "extractTooltip", at = @At("HEAD"))
	private void pvpclient$noteTheHoveredItem(CallbackInfo info) {
		LongTooltips.hover(pvpclient$itemShowingItsTooltip());
	}

	@ModifyReturnValue(method = "mouseScrolled", at = @At("RETURN"))
	private boolean pvpclient$scrollTheTooltip(boolean taken, double mouseX, double mouseY, double scrollX,
			double scrollY) {
		return taken || LongTooltips.scroll(pvpclient$itemShowingItsTooltip(), scrollY);
	}

	@Unique
	private HoveredItem pvpclient$itemShowingItsTooltip() {
		if (hoveredSlot == null || !hoveredSlot.hasItem() || !menu.getCarried().isEmpty()) {
			return null;
		}
		return new HoveredItem(menu.containerId, hoveredSlot.index, hoveredSlot.getItem().getHoverName().getString());
	}
}
