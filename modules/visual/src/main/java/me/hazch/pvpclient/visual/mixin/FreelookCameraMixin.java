package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.visual.freelook.Freelook;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The world camera in freelook. Every read of the entity's rotation in {@code transformCamera} is replaced (the
 * third person orbit, its wall check and the final turn), so they agree with each other.
 */
@Mixin(GameRenderer.class)
abstract class FreelookCameraMixin {

	private static final String YAW = "Lnet/minecraft/entity/Entity;yaw:F";
	private static final String LAST_YAW = "Lnet/minecraft/entity/Entity;lastYaw:F";
	private static final String PITCH = "Lnet/minecraft/entity/Entity;pitch:F";
	private static final String LAST_PITCH = "Lnet/minecraft/entity/Entity;lastPitch:F";
	/** Five reads of the current value and four of the previous tick's, for each angle. */
	private static final int READS = 9;

	@ModifyExpressionValue(
		method = "transformCamera",
		at = {@At(value = "FIELD", target = YAW), @At(value = "FIELD", target = LAST_YAW)},
		require = READS
	)
	private float pvpclient$freelookYaw(float vanilla) {
		return Freelook.yaw(vanilla);
	}

	@ModifyExpressionValue(
		method = "transformCamera",
		at = {@At(value = "FIELD", target = PITCH), @At(value = "FIELD", target = LAST_PITCH)},
		require = READS
	)
	private float pvpclient$freelookPitch(float vanilla) {
		return Freelook.pitch(vanilla);
	}
}
