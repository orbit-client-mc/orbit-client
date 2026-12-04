package me.hazch.pvpclient.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import me.hazch.pvpclient.measure.FrameMeter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game calls {@code flipFrame} once per frame, to show it. */
@Mixin(RenderSystem.class)
abstract class FrameEndMixin {
	@Inject(method = "flipFrame", at = @At("HEAD"))
	private static void pvpclient$frameEnd(CallbackInfo info) {
		FrameMeter.frameEnd();
	}
}
