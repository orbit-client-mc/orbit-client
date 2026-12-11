package me.hazch.pvpclient.hud.mixin;

import me.hazch.pvpclient.core.hud.HudRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws every HUD element of every module after the vanilla HUD, so they sit on top of it. */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void pvpclient$renderHud(float tickDelta, CallbackInfo ci) {
		HudRenderer.renderInGame(minecraft);
	}
}
