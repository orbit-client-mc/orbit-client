package me.hazch.pvpclient.mixin;

import com.mojang.blaze3d.platform.DisplayData;
import me.hazch.pvpclient.window.WindowMemory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The window opens with its last size and maximized state, and both are saved before it closes (see
 * {@link WindowMemory}).
 */
@Mixin(Minecraft.class)
abstract class WindowMemoryMixin {

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;<init>("
		+ "Lcom/mojang/blaze3d/platform/WindowEventHandler;Lcom/mojang/blaze3d/platform/DisplayData;Ljava/lang/String;Z"
		+ "Ljava/lang/String;Lcom/mojang/blaze3d/platform/MonitorManager;Lcom/mojang/renderpearl/api/device/GpuBackend;I)V"),
		index = 1)
	private DisplayData pvpclient$lastWindowSize(DisplayData requested) {
		Options options = ((Minecraft) (Object) this).options;
		return WindowMemory.beforeWindow(requested, options.overrideWidth > 0 && options.overrideHeight > 0);
	}

	/** Once every handler exists: the resize this causes reaches the game with the first events it reads. */
	@Inject(method = "<init>", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/platform/SDLEventHandler;pumpEvents()V"))
	private void pvpclient$lastWindowMaximized(CallbackInfo info) {
		Minecraft minecraft = (Minecraft) (Object) this;
		WindowMemory.afterWindow(minecraft.getWindow(), minecraft.options.fullscreen().get());
	}

	@Inject(method = "close", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;close()V"))
	private void pvpclient$rememberWindow(CallbackInfo info) {
		WindowMemory.beforeClose(((Minecraft) (Object) this).getWindow());
	}
}
