package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.post.PackBridge;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The shimmer of enchanted armor, drawn over the armor by its own program in a shader pack. */
@Mixin(AbstractArmorLayer.class)
abstract class ArmorLayerStagesMixin {

	@WrapOperation(
		method = "renderArmor(Lnet/minecraft/entity/living/LivingEntity;FFFFFFFI)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/entity/layer/AbstractArmorLayer;renderEnchantmentGlint("
				+ "Lnet/minecraft/entity/living/LivingEntity;Lnet/minecraft/client/render/model/Model;FFFFFFF)V"
		)
	)
	private void pvpclient$glintStage(AbstractArmorLayer<?> layer, LivingEntity entity, Model model, float limbSwing, float limbSwingAmount,
			float tickDelta, float age, float headYaw, float headPitch, float scale, Operation<Void> original) {
		if (PackBridge.isShadowPass()) {
			// The shimmer is a glow added over the armor: in the shadow map it would only tint the coloured shadows.
			return;
		}
		PackBridge.enterStage(GeometryStage.ARMOR_GLINT);
		try {
			original.call(layer, entity, model, limbSwing, limbSwingAmount, tickDelta, age, headYaw, headPitch, scale);
		} finally {
			PackBridge.exitStage(GeometryStage.ARMOR_GLINT);
		}
	}
}
