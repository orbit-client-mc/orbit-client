package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import me.hazch.pvpclient.visual.view.Distractions;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The water veil and the fire in front of the camera, for "fewer distractions". */
@Mixin(ScreenEffectRenderer.class)
abstract class DistractionsScreenEffectMixin {
	@Inject(method = "submitWater", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$hideTheWater(PlayerRenderState.WaterOverlay overlay, PoseStack poseStack,
			SubmitNodeCollector collector, CallbackInfo info) {
		if (Distractions.hideWaterOverlay()) {
			info.cancel();
		}
	}

	@Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$hideTheFire(PoseStack poseStack, SubmitNodeCollector collector,
			TextureAtlasSprite sprite, CallbackInfo info) {
		if (!Distractions.showFire()) {
			info.cancel();
		}
	}

	/** The collector keeps a copy of the pose when the fire is submitted, so the extra drop can be undone at once. */
	@WrapOperation(method = "submitFire", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V"))
	private static void pvpclient$lowerTheFire(SubmitNodeCollector collector, PoseStack poseStack, RenderType type,
			SubmitNodeCollector.CustomGeometryRenderer renderer, Operation<Void> original) {
		float drop = Distractions.fireDrop();
		if (drop == 0.0F) {
			original.call(collector, poseStack, type, renderer);
			return;
		}
		poseStack.pushPose();
		poseStack.translate(0.0F, drop, 0.0F);
		try {
			original.call(collector, poseStack, type, renderer);
		} finally {
			poseStack.popPose();
		}
	}
}
