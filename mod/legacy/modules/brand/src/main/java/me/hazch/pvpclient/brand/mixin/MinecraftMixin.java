package me.hazch.pvpclient.brand.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import me.hazch.pvpclient.brand.AnimatedSplash;
import me.hazch.pvpclient.brand.Brand;
import me.hazch.pvpclient.brand.SplashBadge;
import me.hazch.pvpclient.brand.WindowIcon;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Window title and icon, and the badge on the loading screen. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	@ModifyArg(method = "initDisplay", at = @At(value = "INVOKE",
		target = "Lorg/lwjgl/opengl/Display;setTitle(Ljava/lang/String;)V"))
	private String pvpclient$windowTitle(String title) {
		return Brand.windowTitle("1.8.9");
	}

	@Inject(method = "initIcon", at = @At("HEAD"), cancellable = true)
	private void pvpclient$windowIcon(CallbackInfo ci) {
		if (WindowIcon.beforeWindow()) {
			ci.cancel();
		}
	}

	/** Between the steps of startup (class loading, renderers, sounds), while the animated loading screen runs. */
	@Inject(method = "init", at = @At("INVOKE"))
	private void pvpclient$readWindowMessages(CallbackInfo ci) {
		AnimatedSplash.pumpWindowMessages();
	}

	/** The animation starts as soon as the window exists, so it covers the first resource load too. */
	@Inject(method = "initDisplay", at = @At("TAIL"))
	private void pvpclient$onceTheWindowExists(CallbackInfo ci) {
		WindowIcon.afterWindow();
		AnimatedSplash.start();
	}

	@Inject(method = "renderLoadingScreen", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/pipeline/RenderTarget;unbindWrite()V"))
	private void pvpclient$splashBadge(CallbackInfo ci) {
		SplashBadge.draw((Minecraft) (Object) this);
	}

	/**
	 * With the animated loading screen running, Minecraft's static frame (drawn off-screen just before) is never
	 * shown: its own swap would fight the animation's.
	 */
	@WrapWithCondition(method = "renderLoadingScreen", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Minecraft;updateDisplay()V"))
	private boolean pvpclient$animatedSplash(Minecraft minecraft) {
		return !AnimatedSplash.start();
	}

	/** Loading is done (the Mojang logo texture is freed here); the game is about to draw its own frames. */
	@Inject(method = "init", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/render/texture/TextureManager;close(Lnet/minecraft/resource/Identifier;)V"))
	private void pvpclient$stopSplash(CallbackInfo ci) {
		AnimatedSplash.stop();
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void pvpclient$stopSplashLate(CallbackInfo ci) {
		AnimatedSplash.stop();
	}
}
