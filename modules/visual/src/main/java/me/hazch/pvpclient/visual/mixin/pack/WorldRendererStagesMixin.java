package me.hazch.pvpclient.visual.mixin.pack;

import me.hazch.pvpclient.visual.post.PackBridge;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import net.minecraft.client.render.world.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The stage switches inside the world renderer's own methods. Whatever stage is open when these run is closed by the
 * caller's {@code finally} ({@code GameRendererStagesMixin}), so none of them needs an exit of its own where noted.
 */
@Mixin(WorldRenderer.class)
abstract class WorldRendererStagesMixin {

	/**
	 * Block entities are drawn after the entities, from the {@code Lighting.turnOn()} that follows the {@code blockentities}
	 * profiler step. Ordinal 0 is the one that ends the spectator outline pass. No exit: leaving {@code ENTITIES}, which this
	 * runs inside, ends it.
	 */
	@Inject(
		method = "renderEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/Culler;F)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/Lighting;turnOn()V", ordinal = 1)
	)
	private void pvpclient$blockEntitiesStage(CallbackInfo ci) {
		PackBridge.enterStage(GeometryStage.BLOCK);
	}

	/**
	 * The spectator outline pass binds a framebuffer of its own, which would take the pack's world framebuffer away. Also read
	 * by {@code renderEntityOutlines()}, which then draws nothing.
	 */
	@Inject(method = "shouldRenderEntityOutlines()Z", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noOutlinesInPack(CallbackInfoReturnable<Boolean> cir) {
		if (PackBridge.holdsWorld()) {
			cir.setReturnValue(false);
		}
	}

	/** The sun: the first texture the sky binds. The sunrise fan before it is {@code SKY_BASIC}. */
	@Inject(
		method = "renderSky(FI)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/texture/TextureManager;bind(Lnet/minecraft/resource/Identifier;)V", ordinal = 0)
	)
	private void pvpclient$sunStage(CallbackInfo ci) {
		PackBridge.enterStage(GeometryStage.SKY_TEXTURED);
	}

	/** The moon is drawn: the third {@code disableTexture()} comes right after its quad, before the stars. */
	@Inject(
		method = "renderSky(FI)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;disableTexture()V", ordinal = 2)
	)
	private void pvpclient$sunAndMoonDone(CallbackInfo ci) {
		PackBridge.exitStage(GeometryStage.SKY_TEXTURED);
	}

	/** The End's sky is one textured cube; vanilla's only call is from {@code renderSky}, inside {@code SKY_BASIC}. */
	@Inject(method = "renderEndSky()V", at = @At("HEAD"))
	private void pvpclient$endSkyStage(CallbackInfo ci) {
		PackBridge.enterStage(GeometryStage.SKY_TEXTURED);
	}

	@Inject(method = "renderEndSky()V", at = @At("RETURN"))
	private void pvpclient$endSkyDone(CallbackInfo ci) {
		PackBridge.exitStage(GeometryStage.SKY_TEXTURED);
	}
}
