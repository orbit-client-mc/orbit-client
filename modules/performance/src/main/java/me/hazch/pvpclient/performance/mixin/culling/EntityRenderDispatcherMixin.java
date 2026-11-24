package me.hazch.pvpclient.performance.mixin.culling;

import me.hazch.pvpclient.performance.culling.EntityCulling;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hidden entities: draw only the name tag (vanilla shows it through walls), skip model, armor and glint. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {

	@Shadow
	public abstract void renderNameTag(Entity entity, float tickDelta);

	@Inject(method = "render(Lnet/minecraft/entity/Entity;FZ)Z", at = @At("HEAD"), cancellable = true)
	private void pvpclient$skipHidden(Entity entity, float tickDelta, boolean skipHitbox, CallbackInfoReturnable<Boolean> cir) {
		if (EntityCulling.isHidden(entity, (EntityRenderDispatcher) (Object) this)) {
			renderNameTag(entity, tickDelta);
			cir.setReturnValue(false);
		}
	}
}
