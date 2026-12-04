package me.hazch.pvpclient.performance.mixin.humanoid;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.humanoid.HumanoidBatch;
import me.hazch.pvpclient.performance.render.humanoid.ModelRenders;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A player's body (or any vanilla humanoid's) collected and drawn at once, see {@link HumanoidBatch}. */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererBatchMixin {

	@WrapOperation(
		method = "renderModel(Lnet/minecraft/entity/living/LivingEntity;FFFFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/Model;render(Lnet/minecraft/entity/Entity;FFFFFF)V")
	)
	private void pvpclient$batchModel(Model model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw,
		float headPitch, float scale, Operation<Void> original) {
		ModelRenders.render(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch, scale, false, original);
	}
}
