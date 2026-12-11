package me.hazch.pvpclient.performance.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.render.VSyncSwitch;
import net.minecraft.client.options.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
abstract class GameOptionsMixin {

	@Shadow
	public boolean useVbo;

	/**
	 * VBOs on by default (as in 1.9+): terrain is drawn from GPU buffers instead of display lists. Set just
	 * before {@code options.txt} is read, so a player who turned them off keeps that choice.
	 */
	@Inject(
		method = "<init>(Lnet/minecraft/client/Minecraft;Ljava/io/File;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/GameOptions;load()V")
	)
	private void pvpclient$defaultToVbo(CallbackInfo ci) {
		useVbo = true;
	}

	/** The vsync toggle in video settings. */
	@WrapOperation(
		method = "set(Lnet/minecraft/client/options/GameOptions$Option;I)V",
		at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setVSyncEnabled(Z)V", remap = false)
	)
	private void pvpclient$adaptiveVsync(boolean enabled, Operation<Void> original) {
		VSyncSwitch.apply(enabled, value -> original.call(value));
	}
}
