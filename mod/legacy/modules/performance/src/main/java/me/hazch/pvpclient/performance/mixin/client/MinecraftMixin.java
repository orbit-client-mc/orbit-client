package me.hazch.pvpclient.performance.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.PerformanceModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.twitch.ErrorTwitchStream;
import net.minecraft.client.twitch.TwitchStream;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	/** Never equal to a key event code, which is always 0 or positive. */
	private static final int NO_KEY = Integer.MIN_VALUE;

	@Shadow
	public GameOptions options;

	@Shadow
	private TwitchStream twitchStream;

	/**
	 * A full GC on every world change and world start freezes the game for hundreds of ms on the lobby to
	 * match transition. The JVM collects the old world on its own; the OOM handler keeps its {@code gc()}.
	 */
	@WrapOperation(
		method = {"setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", "startGame"},
		at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V", remap = false)
	)
	private void pvpclient$skipExplicitGc(Operation<Void> original) {
	}

	/** {@code glGetError} several times per frame forces a CPU/GPU sync on many drivers. */
	@Inject(method = "logGlError", at = @At("HEAD"), cancellable = true)
	private void pvpclient$skipGlErrorCheck(String message, CallbackInfo ci) {
		if (!Boolean.getBoolean(PerformanceModule.GL_ERRORS_PROPERTY)) {
			ci.cancel();
		}
	}

	/** Twitch shut down this API years ago: skip loading its natives and use the built-in "unavailable" stream. */
	@Inject(method = "initTwitchStream", at = @At("HEAD"), cancellable = true)
	private void pvpclient$disableTwitch(CallbackInfo ci) {
		twitchStream = new ErrorTwitchStream(new UnsupportedOperationException("Twitch streaming is not available"));
		ci.cancel();
	}

	/** F6/F7/F8/F9-style stream keys would otherwise open a "stream unavailable" screen mid-fight. */
	@WrapOperation(
		method = "handleGuiKeyBindings",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/KeyBinding;getKeyCode()I")
	)
	private int pvpclient$ignoreStreamKeys(KeyBinding binding, Operation<Integer> original) {
		boolean streamKey = binding == options.streamStartStopKey || binding == options.streamPauseKey
			|| binding == options.streamCommercialKey || binding == options.streamToggleMicKey;
		return streamKey ? NO_KEY : original.call(binding);
	}
}
