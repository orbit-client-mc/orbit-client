package me.hazch.pvpclient.security.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.security.guard.SessionLogRedactor;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps the access token out of {@code latest.log}. WrapOperation (not Redirect) so other mods can chain. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	@WrapOperation(
		method = "<init>",
		at = @At(value = "INVOKE", target = "Lorg/apache/logging/log4j/Logger;info(Ljava/lang/String;)V", remap = false)
	)
	private void pvpclient$redactSessionId(Logger logger, String message, Operation<Void> original) {
		original.call(logger, SessionLogRedactor.redact(message));
	}
}
