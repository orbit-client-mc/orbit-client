package me.hazch.pvpclient.performance.mixin.nametag;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.nametag.NameTagBatch;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hands each entity's lightmap coordinates to the label batch, so a queued label keeps its entity's brightness. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {

	@WrapOperation(
		method = {"render(Lnet/minecraft/entity/Entity;FZ)Z", "renderNameTag(Lnet/minecraft/entity/Entity;F)V"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GLX;multiTexCoord2f(IFF)V")
	)
	private void pvpclient$rememberLight(int texture, float u, float v, Operation<Void> original) {
		NameTagBatch.INSTANCE.setLight(u, v);
		original.call(texture, u, v);
	}
}
