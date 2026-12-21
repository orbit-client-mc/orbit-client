package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.hazch.pvpclient.visual.freelook.OwnNameTag;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Your own name tag, seen from the freelook camera. */
@Mixin(LivingEntityRenderer.class)
abstract class FreelookNameTagMixin {
	@ModifyReturnValue(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"))
	private boolean pvpclient$showYourOwnName(boolean shown, LivingEntity entity, double distanceToCameraSq) {
		return shown || OwnNameTag.isShown(entity);
	}
}
