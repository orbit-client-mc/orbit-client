package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.nio.FloatBuffer;
import me.hazch.pvpclient.visual.post.PackBridge;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.layer.EnderDragonEyesLayer;
import net.minecraft.client.render.entity.layer.EndermanEyesLayer;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;
import net.minecraft.client.render.entity.layer.SpiderEyesLayer;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The glowing eyes of spiders, endermen and the dragon are a layer drawn over the entity; a shader pack draws them with their own
 * program (they glow, so they are not lit like the rest of the entity). The red flash of a mob that was hit, and the white one of a
 * creeper about to blow, are a texture combiner of the fixed pipeline that a program ignores; the pack is told the tint instead.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererStagesMixin {

	/** The colour the combiner mixes in: red, green, blue and how much of it. */
	@Shadow
	protected FloatBuffer tintBuffer;

	@Inject(method = "setupOverlayColor(Lnet/minecraft/entity/living/LivingEntity;FZ)Z", at = @At("RETURN"))
	private void pvpclient$tintTheProgram(LivingEntity entity, float tickDelta, boolean alwaysRender, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) {
			PackBridge.setEntityColor(tintBuffer.get(0), tintBuffer.get(1), tintBuffer.get(2), tintBuffer.get(3));
		}
	}

	@Inject(method = "tearDownOverlayColor()V", at = @At("HEAD"))
	private void pvpclient$untintTheProgram(CallbackInfo ci) {
		PackBridge.setEntityColor(0.0F, 0.0F, 0.0F, 0.0F);
	}

	@WrapOperation(
		method = "renderLayers(Lnet/minecraft/entity/living/LivingEntity;FFFFFFF)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/entity/layer/EntityRenderLayer;render(Lnet/minecraft/entity/living/LivingEntity;FFFFFFF)V"
		)
	)
	private void pvpclient$eyesStage(EntityRenderLayer<?> layer, LivingEntity entity, float limbSwing, float limbSwingAmount, float tickDelta,
			float age, float headYaw, float headPitch, float scale, Operation<Void> original) {
		boolean eyes = layer instanceof SpiderEyesLayer || layer instanceof EndermanEyesLayer || layer instanceof EnderDragonEyesLayer;
		if (!eyes) {
			original.call(layer, entity, limbSwing, limbSwingAmount, tickDelta, age, headYaw, headPitch, scale);
			return;
		}
		if (PackBridge.isShadowPass()) {
			// Eyes glow over the model: they cast no shadow of their own.
			return;
		}
		PackBridge.enterStage(GeometryStage.SPIDER_EYES);
		try {
			original.call(layer, entity, limbSwing, limbSwingAmount, tickDelta, age, headYaw, headPitch, scale);
		} finally {
			PackBridge.exitStage(GeometryStage.SPIDER_EYES);
		}
	}
}
