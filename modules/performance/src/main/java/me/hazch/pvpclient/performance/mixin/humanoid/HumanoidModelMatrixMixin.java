package me.hazch.pvpclient.performance.mixin.humanoid;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.humanoid.HumanoidBatch;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The matrix steps of the humanoid and player models' own render code (sneaking offset, baby scale, the overlay layers'
 * push and pop) go to the batch's matrix while it collects, see {@link HumanoidBatch}.
 */
@Mixin({HumanoidModel.class, PlayerModel.class})
abstract class HumanoidModelMatrixMixin {

	private static final String RENDER = "render(Lnet/minecraft/entity/Entity;FFFFFF)V";
	private static final String GL = "Lnet/minecraft/client/render/platform/GlStateManager;";

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = GL + "pushMatrix()V"))
	private void pvpclient$push(Operation<Void> original) {
		if (HumanoidBatch.isCapturing()) {
			HumanoidBatch.matrix().push();
		} else {
			original.call();
		}
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = GL + "popMatrix()V"))
	private void pvpclient$pop(Operation<Void> original) {
		if (HumanoidBatch.isCapturing()) {
			HumanoidBatch.matrix().pop();
		} else {
			original.call();
		}
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = GL + "translatef(FFF)V"))
	private void pvpclient$translate(float x, float y, float z, Operation<Void> original) {
		if (HumanoidBatch.isCapturing()) {
			HumanoidBatch.matrix().translate(x, y, z);
		} else {
			original.call(x, y, z);
		}
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = GL + "scalef(FFF)V"))
	private void pvpclient$scale(float x, float y, float z, Operation<Void> original) {
		if (HumanoidBatch.isCapturing()) {
			HumanoidBatch.matrix().scale(x, y, z);
		} else {
			original.call(x, y, z);
		}
	}
}
