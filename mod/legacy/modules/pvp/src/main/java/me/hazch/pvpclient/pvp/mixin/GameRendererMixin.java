package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.LegacyPvpOptions;
import me.hazch.pvpclient.pvp.PvpOptions;
import me.hazch.pvpclient.pvp.input.Sensitivity;
import net.minecraft.client.render.GameRenderer;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fresh mouse input right before the camera turns, and the precise sensitivity. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {

	/** Mouse motion that arrived while the ticks ran turns the camera this frame instead of the next one. */
	@Inject(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Mouse;tick()V"))
	private void pvpclient$pollBeforeCamera(float tickDelta, long startTime, CallbackInfo ci) {
		if (ClientConfig.get(LegacyPvpOptions.FRESH_INPUT)) {
			Display.processMessages();
		}
	}

	@ModifyExpressionValue(
		method = "render(FJ)V",
		at = @At(value = "FIELD", target = "Lnet/minecraft/client/options/GameOptions;mouseSensitivity:F")
	)
	private float pvpclient$preciseSensitivity(float vanilla) {
		return ClientConfig.get(PvpOptions.PRECISE_SENSITIVITY)
			? Sensitivity.optionValue(ClientConfig.get(PvpOptions.SENSITIVITY))
			: vanilla;
	}

	@ModifyArg(
		method = "render(FJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;updateLocalPlayerCamera(FF)V"
		),
		index = 1
	)
	private float pvpclient$verticalSensitivity(float pitchDelta) {
		return ClientConfig.get(PvpOptions.PRECISE_SENSITIVITY)
			? Sensitivity.vertical(pitchDelta, ClientConfig.get(PvpOptions.VERTICAL_SENSITIVITY))
			: pitchDelta;
	}
}
