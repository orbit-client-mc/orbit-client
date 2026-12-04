package me.hazch.pvpclient.visual.mixin.shadow;

import me.hazch.pvpclient.visual.post.PackBridge;
import org.embeddedt.embeddium.impl.render.chunk.DefaultChunkRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Celeritas keeps, for each region, the draw commands it worked out for the camera: only the faces that point at it, and cached
 * until the view changes. The shadow camera looks the other way and needs every face, and its commands must not replace the
 * camera's.
 */
@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class DefaultChunkRendererShadowMixin {

	@Inject(method = "useBlockFaceCulling()Z", at = @At("HEAD"), cancellable = true)
	private void pvpclient$allFacesInTheShadowMap(CallbackInfoReturnable<Boolean> cir) {
		if (PackBridge.isShadowPass()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "getRenderView()Ljava/lang/Object;", at = @At("HEAD"), cancellable = true)
	private void pvpclient$theShadowCamerasView(CallbackInfoReturnable<Object> cir) {
		if (PackBridge.isShadowPass()) {
			cir.setReturnValue(PackBridge.shadowView());
		}
	}
}
