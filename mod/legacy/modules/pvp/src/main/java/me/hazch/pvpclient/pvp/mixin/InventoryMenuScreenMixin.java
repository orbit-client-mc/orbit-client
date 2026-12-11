package me.hazch.pvpclient.pvp.mixin;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla crash: a container that closes on Esc or the inventory key still gets the rest of that tick's key
 * events. A hotbar, drop or pick key among them clicks the hovered chest slot, but the click is applied to
 * the player's current menu, already back to the smaller own inventory ("Index 49 out of bounds for
 * length 45"). Lower indices would silently click the wrong slot, so any click from a stale menu is dropped.
 */
@Mixin(InventoryMenuScreen.class)
abstract class InventoryMenuScreenMixin extends Screen {

	@Shadow
	public InventoryMenu menu;

	@Inject(method = "clickSlot", at = @At("HEAD"), cancellable = true)
	private void pvpclient$ignoreStaleMenuClick(InventorySlot actualSlot, int slot, int clickData, int actionType, CallbackInfo ci) {
		if (minecraft.player == null || minecraft.player.menu != menu) {
			ci.cancel();
		}
	}
}
