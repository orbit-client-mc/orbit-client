package me.hazch.pvpclient.font.mixin;

import me.hazch.pvpclient.font.TextBlend;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps {@link TextBlend} up to date; the game's own record of the switch is out of reach. */
@Mixin(GlStateManager.class)
abstract class GlStateManagerMixin {

	@Inject(method = "enableBlend", at = @At("HEAD"))
	private static void pvpclient$blendOn(CallbackInfo ci) {
		TextBlend.switched(true);
	}

	@Inject(method = "disableBlend", at = @At("HEAD"))
	private static void pvpclient$blendOff(CallbackInfo ci) {
		TextBlend.switched(false);
	}
}
