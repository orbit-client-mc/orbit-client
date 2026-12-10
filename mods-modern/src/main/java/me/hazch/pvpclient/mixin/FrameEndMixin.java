package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.measure.FrameMeter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game shows each frame once, at the end of {@code renderFrame}. */
@Mixin(Minecraft.class)
abstract class FrameEndMixin {
	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;present()V"))
	private void pvpclient$frameEnd(boolean renderLevel, CallbackInfo info) {
		FrameMeter.frameEnd();
	}
}
