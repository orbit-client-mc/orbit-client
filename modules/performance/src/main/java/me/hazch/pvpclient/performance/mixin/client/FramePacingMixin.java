package me.hazch.pvpclient.performance.mixin.client;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.cache.ClientTicks;
import me.hazch.pvpclient.performance.mixin.profiler.ProfilerAccessor;
import me.hazch.pvpclient.performance.profiler.FrameProfiler;
import me.hazch.pvpclient.performance.render.VSyncSwitch;
import net.minecraft.client.Minecraft;
import net.minecraft.util.profiler.Profiler;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Frame pacing. Vanilla reads input, swaps, then sleeps for the frame limiter, so the next frame acts on
 * input that is a whole sleep old. Here the frame is swapped, the limiter sleeps, and only then is input
 * read, so mouse movement reaches the screen up to one limiter wait sooner. Same work, different order.
 */
@Mixin(Minecraft.class)
abstract class FramePacingMixin {

	@Shadow
	@Final
	public Profiler profiler;

	@Shadow
	public abstract boolean isFramerateValid();

	@Shadow
	public abstract int getMaxFramerate();

	@Shadow
	protected abstract void updateWindow();

	@Inject(method = "tick", at = @At("HEAD"))
	private void pvpclient$countTick(CallbackInfo ci) {
		ClientTicks.advance();
	}

	@WrapOperation(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateDisplay()V"))
	private void pvpclient$swapSleepThenPoll(Minecraft minecraft, Operation<Void> original) {
		profiler.push("display_update");
		Display.swapBuffers();
		if (FrameProfiler.isActive()) {
			FrameProfiler.onFrame(((ProfilerAccessor) profiler).pvpclient$timesByLocation());
		}
		profiler.swap("fpslimit_wait");
		if (isFramerateValid()) {
			Display.sync(getMaxFramerate());
		}
		profiler.swap("input_poll");
		Display.processMessages();
		profiler.pop();
		updateWindow();
	}

	/** The limiter already ran between swap and input in {@link #pvpclient$swapSleepThenPoll}. */
	@WrapWithCondition(method = "runGame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;sync(I)V", remap = false))
	private boolean pvpclient$skipLateSync(int fps) {
		return false;
	}

	@WrapOperation(
		method = {"init", "toggleFullscreen"},
		at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setVSyncEnabled(Z)V", remap = false)
	)
	private void pvpclient$adaptiveVsync(boolean enabled, Operation<Void> original) {
		VSyncSwitch.apply(enabled, value -> original.call(value));
	}
}
