package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.LongTooltips;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game moves a tooltip up until its bottom fits, even if its top then leaves the screen. */
@Mixin(GuiGraphicsExtractor.class)
abstract class TooltipPlacementMixin {
	@WrapOperation(method = "tooltip", require = 1, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;positionTooltip(IIIIII)Lorg/joml/Vector2ic;"))
	private Vector2ic pvpclient$keepTheTopOnScreen(ClientTooltipPositioner positioner, int screenWidth,
			int screenHeight, int mouseX, int mouseY, int width, int height, Operation<Vector2ic> original) {
		Vector2ic position = original.call(positioner, screenWidth, screenHeight, mouseX, mouseY, width, height);
		return LongTooltips.place(position, width, height, screenHeight);
	}

	@Inject(method = "tooltip", at = @At("RETURN"))
	private void pvpclient$drawScrollBar(CallbackInfo info) {
		LongTooltips.drawBar((GuiGraphicsExtractor) (Object) this);
	}
}
