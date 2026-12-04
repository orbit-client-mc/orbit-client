package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.visual.freelook.Freelook;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles face the freelook camera: their billboard vectors come from {@code Camera.setup}. */
@Mixin(Camera.class)
abstract class FreelookParticleMixin {

	@ModifyExpressionValue(
		method = "setup",
		at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/player/PlayerEntity;yaw:F")
	)
	private static float pvpclient$freelookYaw(float vanilla) {
		return Freelook.yaw(vanilla);
	}

	@ModifyExpressionValue(
		method = "setup",
		at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/player/PlayerEntity;pitch:F")
	)
	private static float pvpclient$freelookPitch(float vanilla) {
		return Freelook.pitch(vanilla);
	}
}
