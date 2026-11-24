package me.hazch.pvpclient.performance.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.NameTags;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cached player display names for name tags (see {@link NameTags}). */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {

	@WrapOperation(
		method = "renderNameTag(Lnet/minecraft/entity/living/LivingEntity;DDD)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/living/LivingEntity;getDisplayName()Lnet/minecraft/text/Text;")
	)
	private Text pvpclient$cachedDisplayName(LivingEntity entity, Operation<Text> original) {
		return NameTags.displayName(entity, () -> original.call(entity));
	}
}
