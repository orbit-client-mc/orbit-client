package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** Times each entity draw (model, armor, glint, name tag) per entity type while the profiler is shown. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {

	@WrapMethod(method = "render(Lnet/minecraft/entity/Entity;F)Z")
	private boolean pvpclient$timeEntity(Entity entity, float tickDelta, Operation<Boolean> original) {
		if (!FrameProfiler.isActive()) {
			return original.call(entity, tickDelta);
		}
		long start = System.nanoTime();
		try {
			return original.call(entity, tickDelta);
		} finally {
			FrameProfiler.recordEntity(entity.getClass(), System.nanoTime() - start);
		}
	}
}
