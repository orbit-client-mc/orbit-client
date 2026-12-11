package me.hazch.pvpclient.visual.mixin.pack;

import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While a shader pack's program draws with the blending or alpha test its {@code shaders.properties} asks for, the game's own
 * changes to them are ignored: it sets them inside the very calls a stage wraps, after the pack's choice was put on. The game's
 * cache of the state is left as it was, so it is true again once the pack puts the raw state back.
 */
@Mixin(GlStateManager.class)
abstract class GlStateManagerLockMixin {

	@Inject(method = "enableBlend()V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$enableBlend(CallbackInfo ci) {
		cancelIfBlendLocked(ci);
	}

	@Inject(method = "disableBlend()V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$disableBlend(CallbackInfo ci) {
		cancelIfBlendLocked(ci);
	}

	@Inject(method = "blendFunc(II)V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$blendFunc(int source, int destination, CallbackInfo ci) {
		cancelIfBlendLocked(ci);
	}

	@Inject(method = "blendFuncSeparate(IIII)V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$blendFuncSeparate(int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha, CallbackInfo ci) {
		cancelIfBlendLocked(ci);
	}

	@Inject(method = "enableAlphaTest()V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$enableAlphaTest(CallbackInfo ci) {
		cancelIfAlphaTestLocked(ci);
	}

	@Inject(method = "disableAlphaTest()V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$disableAlphaTest(CallbackInfo ci) {
		cancelIfAlphaTestLocked(ci);
	}

	@Inject(method = "alphaFunc(IF)V", at = @At("HEAD"), cancellable = true)
	private static void pvpclient$alphaFunc(int function, float reference, CallbackInfo ci) {
		cancelIfAlphaTestLocked(ci);
	}

	private static void cancelIfBlendLocked(CallbackInfo ci) {
		if (PackBridge.isBlendLocked()) {
			ci.cancel();
		}
	}

	private static void cancelIfAlphaTestLocked(CallbackInfo ci) {
		if (PackBridge.isAlphaTestLocked()) {
			ci.cancel();
		}
	}
}
