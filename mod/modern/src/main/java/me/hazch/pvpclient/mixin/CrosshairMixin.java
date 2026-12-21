package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import me.hazch.pvpclient.visual.crosshair.Crosshair;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The custom crosshair takes the place of the game's sprite only. A Fabric HUD element replacing the whole crosshair
 * would also lose what the game decides around it: when it shows, and the attack indicator under it.
 */
@Mixin(Hud.class)
abstract class CrosshairMixin {
	@WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	private void pvpclient$drawTheCustomCrosshair(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
			int x, int y, int width, int height, Operation<Void> original) {
		if (Crosshair.enabled()) {
			Crosshair.draw(graphics);
		} else {
			original.call(graphics, pipeline, sprite, x, y, width, height);
		}
	}
}
