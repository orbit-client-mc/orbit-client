package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.visual.freelook.Freelook;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The camera takes the freelook angles instead of the player's. Culling, name tags, particles and the fog all follow
 * the camera, so nothing else needs them.
 */
@Mixin(Camera.class)
abstract class FreelookCameraMixin {
	@ModifyExpressionValue(method = "alignWithEntity",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float pvpclient$freelookYaw(float yaw) {
		return Freelook.yaw(yaw);
	}

	@ModifyExpressionValue(method = "alignWithEntity",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float pvpclient$freelookPitch(float pitch) {
		return Freelook.pitch(pitch);
	}
}
