package me.hazch.pvpclient.performance.mixin.render;

import me.hazch.pvpclient.performance.nametag.NameTagBatch;
import me.hazch.pvpclient.performance.render.ReloadTrace;
import net.minecraft.client.render.world.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diagnostic: names who triggers a full world renderer reload (see {@link ReloadTrace}). Also opens and draws the
 * name tag batch around the entity pass (see {@link NameTagBatch}).
 */
@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {

	@Inject(method = "reload()V", at = @At("HEAD"))
	private void pvpclient$traceReload(CallbackInfo ci) {
		ReloadTrace.logCaller();
	}

	@Inject(method = "renderEntities", at = @At("HEAD"))
	private void pvpclient$openNameTags(CallbackInfo ci) {
		NameTagBatch.INSTANCE.open();
	}

	/** After every entity, before block entities: same matrix and lightmap state the labels were queued under. */
	@Inject(method = "renderEntities", at = {
		@At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=blockentities"),
		@At("RETURN")
	})
	private void pvpclient$drawNameTags(CallbackInfo ci) {
		NameTagBatch.INSTANCE.flush();
	}
}
