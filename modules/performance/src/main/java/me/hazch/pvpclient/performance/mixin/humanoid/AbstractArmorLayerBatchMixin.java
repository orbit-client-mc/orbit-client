package me.hazch.pvpclient.performance.mixin.humanoid;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.humanoid.HumanoidBatch;
import me.hazch.pvpclient.performance.render.humanoid.ModelRenders;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An armour piece built once and drawn for its base, its leather overlay and both glint passes, see {@link HumanoidBatch}.
 */
@Mixin(AbstractArmorLayer.class)
abstract class AbstractArmorLayerBatchMixin {

	private static final String RENDER_ARMOR = "renderArmor(Lnet/minecraft/entity/living/LivingEntity;FFFFFFFI)V";
	private static final String RENDER_GLINT =
		"renderEnchantmentGlint(Lnet/minecraft/entity/living/LivingEntity;Lnet/minecraft/client/render/model/Model;FFFFFFF)V";
	private static final String MODEL_RENDER = "Lnet/minecraft/client/render/model/Model;render(Lnet/minecraft/entity/Entity;FFFFFF)V";

	@WrapMethod(method = RENDER_ARMOR)
	private void pvpclient$onePiece(LivingEntity entity, float limbSwing, float limbSwingAmount, float tickDelta, float age, float headYaw,
		float headPitch, float scale, int slot, Operation<Void> original) {
		HumanoidBatch.enterArmorPiece();
		try {
			original.call(entity, limbSwing, limbSwingAmount, tickDelta, age, headYaw, headPitch, scale, slot);
		} finally {
			HumanoidBatch.exitArmorPiece();
		}
	}

	@WrapOperation(method = {RENDER_ARMOR, RENDER_GLINT}, at = @At(value = "INVOKE", target = MODEL_RENDER))
	private void pvpclient$batchPiece(Model model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw,
		float headPitch, float scale, Operation<Void> original) {
		ModelRenders.render(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch, scale, true, original);
	}
}
