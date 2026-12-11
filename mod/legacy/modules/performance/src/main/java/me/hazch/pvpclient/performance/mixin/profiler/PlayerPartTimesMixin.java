package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import me.hazch.pvpclient.performance.profiler.PartLabels;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Times the parts of drawing a player (model, animation, each layer, name tag) while the profiler is shown, to
 * see where the ~76 us per player go. Only players are timed. The clock includes any wait the driver imposes
 * inside a GL call, so read the numbers together with the "limit: CPU/GPU" line of the same window.
 */
@Mixin(LivingEntityRenderer.class)
abstract class PlayerPartTimesMixin {

	private static final String RENDER = "render(Lnet/minecraft/entity/living/LivingEntity;DDDFF)V";
	private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/entity/living/LivingEntity;FFFFFFF)V";

	@Unique
	private static long pvpclient$start(Entity entity) {
		return entity instanceof PlayerEntity ? FrameProfiler.partStart() : 0L;
	}

	@WrapMethod(method = "renderModel(Lnet/minecraft/entity/living/LivingEntity;FFFFFF)V")
	private void pvpclient$timeModel(LivingEntity entity, float limbAngle, float limbDistance, float age,
		float headYaw, float headPitch, float scale, Operation<Void> original) {
		long start = pvpclient$start(entity);
		try {
			original.call(entity, limbAngle, limbDistance, age, headYaw, headPitch, scale);
		} finally {
			FrameProfiler.recordPart(PartLabels.PLAYER_MODEL, start);
		}
	}

	@WrapOperation(
		method = RENDER,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/Model;setupAnimation(FFFFFFLnet/minecraft/entity/Entity;)V")
	)
	private void pvpclient$timeAnimation(Model model, float limbAngle, float limbDistance, float age,
		float headYaw, float headPitch, float scale, Entity entity, Operation<Void> original) {
		long start = pvpclient$start(entity);
		try {
			original.call(model, limbAngle, limbDistance, age, headYaw, headPitch, scale, entity);
		} finally {
			FrameProfiler.recordPart(PartLabels.PLAYER_ANIMATION, start);
		}
	}

	@WrapMethod(method = RENDER_LAYERS)
	private void pvpclient$timeLayers(LivingEntity entity, float limbAngle, float limbDistance, float tickDelta,
		float age, float headYaw, float headPitch, float scale, Operation<Void> original) {
		long start = pvpclient$start(entity);
		try {
			original.call(entity, limbAngle, limbDistance, tickDelta, age, headYaw, headPitch, scale);
		} finally {
			FrameProfiler.recordPart(PartLabels.PLAYER_LAYERS, start);
		}
	}

	@WrapOperation(
		method = RENDER_LAYERS,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/layer/EntityRenderLayer;render(Lnet/minecraft/entity/living/LivingEntity;FFFFFFF)V")
	)
	private void pvpclient$timeLayer(EntityRenderLayer<?> layer, LivingEntity entity, float limbAngle,
		float limbDistance, float tickDelta, float age, float headYaw, float headPitch, float scale,
		Operation<Void> original) {
		long start = pvpclient$start(entity);
		try {
			original.call(layer, entity, limbAngle, limbDistance, tickDelta, age, headYaw, headPitch, scale);
		} finally {
			FrameProfiler.recordPart(PartLabels.layer(layer.getClass()), start);
		}
	}

	@WrapMethod(method = "renderNameTag(Lnet/minecraft/entity/living/LivingEntity;DDD)V")
	private void pvpclient$timeNameTag(LivingEntity entity, double x, double y, double z, Operation<Void> original) {
		long start = pvpclient$start(entity);
		try {
			original.call(entity, x, y, z);
		} finally {
			FrameProfiler.recordPart(PartLabels.PLAYER_NAME_TAG, start);
		}
	}
}
