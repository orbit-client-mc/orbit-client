package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.nametags.NameTagRendering;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NameTagFeatureRenderer.class)
abstract class NameTagFeatureRendererMixin {
	@Inject(method = "renderTranslucent", at = @At("HEAD"))
	private void pvpclient$beginPass(CallbackInfo info) {
		NameTagRendering.beginPass();
	}

	@Inject(method = "renderTranslucent", at = @At("RETURN"))
	private void pvpclient$endPass(CallbackInfo info) {
		NameTagRendering.endPass();
	}

	// Both calls: the see-through pass and the normal one.
	@WrapOperation(method = "renderTranslucent", require = 2, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4fc;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)V"))
	private void pvpclient$drawName(Font font, Component text, float x, float y, int color, boolean shadow,
			Matrix4fc pose, MultiBufferSource buffers, Font.DisplayMode displayMode, int backgroundColor, int light,
			Operation<Void> original) {
		if (!NameTagRendering.draw(font, text, x, y, color, shadow, pose, buffers, displayMode, backgroundColor, light)) {
			original.call(font, text, x, y, color, shadow, pose, buffers, displayMode, backgroundColor, light);
		}
	}
}
