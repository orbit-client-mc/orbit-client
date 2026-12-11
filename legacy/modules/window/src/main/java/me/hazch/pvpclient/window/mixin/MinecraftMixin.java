package me.hazch.pvpclient.window.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.window.BorderlessWindow;
import me.hazch.pvpclient.window.WindowMemory;
import me.hazch.pvpclient.window.WindowResize;
import me.hazch.pvpclient.window.WindowState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The window opens as it was last closed (see {@link WindowMemory}). It gets its frame back before fullscreen is
 * toggled; otherwise the borderless size would be saved as the normal one. And the game follows the window's size
 * even when its resize flag was lost.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	@Shadow
	public int width;

	@Shadow
	public int height;

	@Shadow
	public GameOptions options;

	@Shadow
	private boolean fullscreen;

	/** The game creates its window with these two. Started with {@code --fullscreen}, it uses the monitor's. */
	@Inject(method = "initDisplayMode", at = @At("HEAD"))
	private void pvpclient$lastWindowSize(CallbackInfo ci) {
		WindowState last = WindowMemory.beforeWindow(width, height);
		if (!fullscreen) {
			width = last.width();
			height = last.height();
		}
	}

	@Inject(method = "initDisplay", at = @At("TAIL"))
	private void pvpclient$lastWindowMaximized(CallbackInfo ci) {
		WindowMemory.afterWindow(fullscreen || options.fullscreen);
	}

	@Inject(method = "shutdown", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;destroy()V",
		remap = false))
	private void pvpclient$rememberWindow(CallbackInfo ci) {
		WindowMemory.beforeClose();
	}

	@Inject(method = "toggleFullscreen", at = @At("HEAD"))
	private void pvpclient$leaveBorderless(CallbackInfo ci) {
		BorderlessWindow.beforeFullscreenChange();
	}

	/** The game still reads the size again and only resizes when it changed (see {@link WindowResize}). */
	@ModifyExpressionValue(method = "updateWindow", at = @At(value = "INVOKE",
		target = "Lorg/lwjgl/opengl/Display;wasResized()Z", remap = false))
	private boolean pvpclient$followWindowSize(boolean flagged) {
		return WindowResize.isPending(flagged, Display.getWidth(), Display.getHeight(), width, height);
	}
}
