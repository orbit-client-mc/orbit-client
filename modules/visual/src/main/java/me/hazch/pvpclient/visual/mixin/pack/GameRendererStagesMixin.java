package me.hazch.pvpclient.visual.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.post.PackBridge;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.world.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The calls the world pass makes for sky, clouds, entities, particles, rain and snow, the world border, the outline of the block
 * looked at, the cracks of the block mined and the hand, each bracketed by the geometry stage a shader pack draws it with. Every
 * stage is left in a {@code finally}, so an exception cannot leave one open.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererStagesMixin {

	/** The camera is set up: {@code setupCamera} has run and the profiler moves on to the frustum. */
	@Inject(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=frustum")
	)
	private void pvpclient$captureCamera(int anaglyphPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
		PackBridge.captureCamera();
	}

	/** Everything opaque is drawn (terrain, entities, particles, weather, world border) and the translucent terrain is next. */
	@Inject(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=translucent")
	)
	private void pvpclient$translucentsBegin(int anaglyphPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
		PackBridge.beginTranslucents();
	}

	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;renderSky(FI)V"
		)
	)
	private void pvpclient$skyStage(WorldRenderer worldRenderer, float tickDelta, int anaglyphPass, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.SKY_BASIC);
		try {
			original.call(worldRenderer, tickDelta, anaglyphPass);
		} finally {
			PackBridge.exitStage(GeometryStage.SKY_BASIC);
		}
	}

	/** Entities, and the block entities {@code WorldRendererStagesMixin} switches to {@code BLOCK} part way through. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;renderEntities("
				+ "Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/Culler;F)V"
		)
	)
	private void pvpclient$entitiesStage(WorldRenderer worldRenderer, Entity camera, Culler culler, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.ENTITIES);
		try {
			original.call(worldRenderer, camera, culler, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.ENTITIES);
		}
	}

	/** The few particles that are lit like entities (item pickup, footsteps...); the rest are drawn by {@link #pvpclient$particlesStage}. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/ParticleManager;renderLit(Lnet/minecraft/entity/Entity;F)V"
		)
	)
	private void pvpclient$litParticlesStage(ParticleManager particles, Entity camera, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.TEXTURED_LIT);
		try {
			original.call(particles, camera, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.TEXTURED_LIT);
		}
	}

	/** The particles. Another module wraps the same call to cull them; the wraps nest and each leaves its stage in a {@code finally}. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/ParticleManager;render(Lnet/minecraft/entity/Entity;F)V"
		)
	)
	private void pvpclient$particlesStage(ParticleManager particles, Entity camera, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.TEXTURED);
		try {
			original.call(particles, camera, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.TEXTURED);
		}
	}

	/** The private helper that {@code render(IFJ)V} calls at both its cloud sites. */
	@WrapOperation(
		method = "renderClouds(Lnet/minecraft/client/render/world/WorldRenderer;FI)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;renderClouds(FI)V"
		)
	)
	private void pvpclient$cloudsStage(WorldRenderer worldRenderer, float tickDelta, int anaglyphPass, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.CLOUDS);
		try {
			original.call(worldRenderer, tickDelta, anaglyphPass);
		} finally {
			PackBridge.exitStage(GeometryStage.CLOUDS);
		}
	}

	/** Rain and snow. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;renderSnowAndRain(F)V")
	)
	private void pvpclient$weatherStage(GameRenderer renderer, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.WEATHER);
		try {
			original.call(renderer, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.WEATHER);
		}
	}

	/** The wall of the world border, drawn lit like the particles that are. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/world/WorldRenderer;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V")
	)
	private void pvpclient$worldBorderStage(WorldRenderer worldRenderer, Entity camera, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.TEXTURED_LIT);
		try {
			original.call(worldRenderer, camera, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.TEXTURED_LIT);
		}
	}

	/** The box around the block that is looked at; the game draws it at two places of {@code render}, and both are wrapped. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;renderBlockOutline("
				+ "Lnet/minecraft/entity/living/player/PlayerEntity;Lnet/minecraft/world/HitResult;IF)V"
		)
	)
	private void pvpclient$outlineStage(WorldRenderer worldRenderer, PlayerEntity player, HitResult target, int pass, float tickDelta,
			Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.LINES);
		try {
			original.call(worldRenderer, player, target, pass, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.LINES);
		}
	}

	/** The cracks on the block being mined. */
	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;renderMiningProgress("
				+ "Lnet/minecraft/client/render/vertex/Tesselator;Lnet/minecraft/client/render/vertex/BufferBuilder;"
				+ "Lnet/minecraft/entity/Entity;F)V"
		)
	)
	private void pvpclient$miningProgressStage(WorldRenderer worldRenderer, Tesselator tesselator, BufferBuilder buffer, Entity camera,
			float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.DAMAGED_BLOCK);
		try {
			original.call(worldRenderer, tesselator, buffer, camera, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.DAMAGED_BLOCK);
		}
	}

	/** The held item only; {@code renderScreenEffects} (water, fire, suffocation overlays) is not a stage yet. */
	@WrapOperation(
		method = "renderItemInHand(FI)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/ItemInHandRenderer;renderInFirstPerson(F)V"
		)
	)
	private void pvpclient$handStage(ItemInHandRenderer renderer, float tickDelta, Operation<Void> original) {
		PackBridge.enterStage(GeometryStage.HAND);
		try {
			original.call(renderer, tickDelta);
		} finally {
			PackBridge.exitStage(GeometryStage.HAND);
		}
	}
}
