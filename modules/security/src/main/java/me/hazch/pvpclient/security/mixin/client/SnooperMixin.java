package me.hazch.pvpclient.security.mixin.client;

import net.minecraft.snooper.Snooper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables the snooper: it posts hardware and session data every 15 minutes over plain HTTP to a Mojang
 * domain that no longer serves it (anyone who registers it would receive the data).
 */
@Mixin(Snooper.class)
abstract class SnooperMixin {

	@Inject(method = "init", at = @At("HEAD"), cancellable = true)
	private void pvpclient$disable(CallbackInfo ci) {
		ci.cancel();
	}
}
