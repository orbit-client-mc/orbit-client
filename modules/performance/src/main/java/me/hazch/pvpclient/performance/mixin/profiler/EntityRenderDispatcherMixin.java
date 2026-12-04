package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import me.hazch.pvpclient.performance.profiler.PartLabels;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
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

	/**
	 * The two-argument draw above is the main view; the shader pack's shadow map calls this one with
	 * {@code hideHitbox = true} (the main view's call passes false), so those draws, which the row above
	 * never sees, are timed here and their parts are filed under the shadow rows.
	 */
	@WrapMethod(method = "render(Lnet/minecraft/entity/Entity;FZ)Z")
	private boolean pvpclient$timeShadowEntity(Entity entity, float tickDelta, boolean hideHitbox, Operation<Boolean> original) {
		if (!hideHitbox || !FrameProfiler.isActive()) {
			return original.call(entity, tickDelta, hideHitbox);
		}
		long start = FrameProfiler.partStart();
		FrameProfiler.setShadowPass(true);
		try {
			return original.call(entity, tickDelta, hideHitbox);
		} finally {
			FrameProfiler.setShadowPass(false);
			FrameProfiler.recordPart(entity instanceof PlayerEntity ? PartLabels.SHADOW_PLAYERS : PartLabels.SHADOW_OTHERS, start);
		}
	}
}
