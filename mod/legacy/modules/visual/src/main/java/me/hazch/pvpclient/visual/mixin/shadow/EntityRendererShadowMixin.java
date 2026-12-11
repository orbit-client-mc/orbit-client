package me.hazch.pvpclient.visual.mixin.shadow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An entity is drawn, and then its name above it: in the shadow map the name would be a floating plate that casts a shadow. Every
 * renderer ends its drawing with this call (the living ones through {@code super.render}), so one place covers them.
 */
@Mixin(EntityRenderer.class)
abstract class EntityRendererShadowMixin {

	@WrapOperation(
		method = "render(Lnet/minecraft/entity/Entity;DDDFF)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/entity/EntityRenderer;renderNameTag(Lnet/minecraft/entity/Entity;DDD)V"
		)
	)
	private void pvpclient$noNamesInTheShadowMap(EntityRenderer<?> renderer, Entity entity, double dx, double dy, double dz,
			Operation<Void> original) {
		if (!PackBridge.isShadowPass()) {
			original.call(renderer, entity, dx, dy, dz);
		}
	}
}
