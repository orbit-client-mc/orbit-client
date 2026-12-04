package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.visual.zoom.Zoom;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While zoomed, the wheel changes the zoom instead of the hotbar slot. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I"))
	private int pvpclient$zoomWheel(int wheel) {
		return Zoom.scroll(wheel) ? 0 : wheel;
	}
}
