package me.hazch.pvpclient.network.mixin.diag;

import me.hazch.pvpclient.network.diag.NetOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the connection diagnostics (F8) after the vanilla HUD. */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void pvpclient$renderNetOverlay(float tickDelta, CallbackInfo ci) {
		NetOverlay.render(minecraft);
	}
}
