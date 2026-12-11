package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mouse delay fix (MC-67665). The crosshair ray uses {@code headYaw}, which only follows the camera once per
 * tick, while the camera itself ({@code yaw}) moves every frame. For the local player the look direction now
 * uses {@code yaw}, so hits land where the crosshair is drawn instead of where it was up to 50 ms earlier.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {

	@ModifyExpressionValue(
		method = "getRotationVector(F)Lnet/minecraft/util/math/Vec3d;",
		at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/LivingEntity;headYaw:F")
	)
	private float pvpclient$useCameraYaw(float headYaw) {
		return (Object) this instanceof LocalClientPlayerEntity player ? player.yaw : headYaw;
	}

	@ModifyExpressionValue(
		method = "getRotationVector(F)Lnet/minecraft/util/math/Vec3d;",
		at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/LivingEntity;lastHeadYaw:F")
	)
	private float pvpclient$useLastCameraYaw(float lastHeadYaw) {
		return (Object) this instanceof LocalClientPlayerEntity player ? player.lastYaw : lastHeadYaw;
	}
}
