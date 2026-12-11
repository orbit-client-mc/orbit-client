package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.hazch.pvpclient.visual.freelook.OwnNameTag;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets your own name tag be drawn in freelook (see {@link OwnNameTag}). */
@Mixin(LivingEntityRenderer.class)
abstract class FreelookNameTagMixin {

	@ModifyReturnValue(method = "shouldRenderNameTag(Lnet/minecraft/entity/living/LivingEntity;)Z", at = @At("RETURN"))
	private boolean pvpclient$ownNameTag(boolean vanilla, LivingEntity entity) {
		return vanilla || OwnNameTag.isShown(entity);
	}
}
