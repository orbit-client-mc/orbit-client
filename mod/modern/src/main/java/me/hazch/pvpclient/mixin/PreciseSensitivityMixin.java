package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.PvpOptions;
import me.hazch.pvpclient.pvp.input.Sensitivity;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

/** The "Sensibilidad precisa" card: the exact sensitivity in percent, and the vertical axis apart. */
@Mixin(MouseHandler.class)
abstract class PreciseSensitivityMixin {

	/** The unboxing of the sensitivity option, the first value the camera maths reads. */
	@ModifyExpressionValue(method = "turnPlayer",
		at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D", ordinal = 0),
		slice = @Slice(from = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Options;sensitivity()Lnet/minecraft/client/OptionInstance;")))
	private double pvpclient$preciseSensitivity(double vanilla) {
		return ClientConfig.get(PvpOptions.PRECISE_SENSITIVITY)
			? Sensitivity.optionValue(ClientConfig.get(PvpOptions.SENSITIVITY))
			: vanilla;
	}

	@ModifyArg(method = "turnPlayer",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 1)
	private double pvpclient$verticalSensitivity(double pitchDelta) {
		return ClientConfig.get(PvpOptions.PRECISE_SENSITIVITY)
			? Sensitivity.vertical(pitchDelta, ClientConfig.get(PvpOptions.VERTICAL_SENSITIVITY))
			: pitchDelta;
	}
}
