package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import me.hazch.pvpclient.brand.BrandBadge;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Orbit badge under Mojang's logo on the loading screen, fading with the logo. */
@Mixin(LoadingOverlay.class)
abstract class BrandLoadingOverlayMixin {

	/** The progress bar's centre, as a share of the screen's height, and half its height: the game's layout. */
	@Unique
	private static final float PVPCLIENT$BAR_CENTRE = 0.8325F;
	@Unique
	private static final int PVPCLIENT$BAR_HALF_HEIGHT = 5;

	@Inject(method = "registerTextures", at = @At("TAIL"))
	private static void pvpclient$registerBadge(TextureManager textures, CallbackInfo info) {
		BrandBadge.registerTexture(textures);
	}

	/** The logo is drawn in two halves; after the second one its place and colour are known. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 1,
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"
			+ "Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
	private void pvpclient$badgeUnderLogo(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier texture,
			int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth,
			int textureHeight, int color, Operation<Void> original) {
		original.call(graphics, pipeline, texture, x, y, u, v, width, height, sourceWidth, sourceHeight, textureWidth,
			textureHeight, color);
		int barTop = (int) (graphics.guiHeight() * PVPCLIENT$BAR_CENTRE) - PVPCLIENT$BAR_HALF_HEIGHT;
		BrandBadge.drawOnLoadingScreen(graphics, y + height, barTop, color);
	}
}
