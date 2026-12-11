package me.hazch.pvpclient.visual.mixin.shadow;

import me.hazch.pvpclient.visual.post.PackBridge;
import org.embeddedt.embeddium.impl.render.chunk.RenderSectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Celeritas has a second pass built into its section manager (a second list of visible sections for a second viewport) that its
 * own game integration never uses. A shader pack's shadow map does: the manager is made with the pass, and says it is inside it
 * while the pack draws the map.
 */
@Mixin(value = RenderSectionManager.class, remap = false)
abstract class RenderSectionManagerShadowMixin {

	/** The constructor the others lead to has a flag for the second pass: it is on. Static, as the constructor has not called {@code super} yet. */
	@ModifyVariable(
		method = "<init>(Lorg/embeddedt/embeddium/impl/render/chunk/RenderPassConfiguration;Ljava/util/function/Supplier;"
			+ "Ljava/util/function/BiFunction;ILorg/embeddedt/embeddium/impl/gl/device/CommandList;IIIZ)V",
		at = @At("HEAD"),
		argsOnly = true
	)
	private static boolean pvpclient$withShadowPass(boolean hasShadowPass) {
		return true;
	}

	@Inject(method = "isInShadowPass()Z", at = @At("HEAD"), cancellable = true)
	private void pvpclient$insideThePacksShadowPass(CallbackInfoReturnable<Boolean> cir) {
		if (PackBridge.isShadowPass()) {
			cir.setReturnValue(true);
		}
	}
}
