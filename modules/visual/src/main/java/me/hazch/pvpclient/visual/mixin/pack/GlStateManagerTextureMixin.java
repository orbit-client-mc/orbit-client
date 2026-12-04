package me.hazch.pvpclient.visual.mixin.pack;

import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game's calls that turn the texture off for a draw with vertex colours only (name tag backgrounds, leashes, lightning,
 * hit boxes...). A shader pack's program reads its texture whatever the game says, so while one is on the pack must be told, to
 * give it a white texel in place of whatever was left bound.
 */
@Mixin(GlStateManager.class)
abstract class GlStateManagerTextureMixin {

	/** After the game has noted the texture is off. */
	@Inject(method = "disableTexture()V", at = @At("TAIL"))
	private static void pvpclient$textureOff(CallbackInfo ci) {
		PackBridge.textureToggled(false);
	}

	/** Before the game notes it is on: the texture that was bound is back in place for what is drawn next. */
	@Inject(method = "enableTexture()V", at = @At("HEAD"))
	private static void pvpclient$textureOn(CallbackInfo ci) {
		PackBridge.textureToggled(true);
	}
}
