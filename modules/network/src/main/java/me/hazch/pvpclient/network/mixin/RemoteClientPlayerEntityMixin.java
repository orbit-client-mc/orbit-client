package me.hazch.pvpclient.network.mixin;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.network.NetworkOptions;
import me.hazch.pvpclient.network.diag.NetStats;
import me.hazch.pvpclient.network.interpolation.InterpolationSteps;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Other players' interpolation length follows the measured jitter when the option is on (off by default). */
@Mixin(RemoteClientPlayerEntity.class)
abstract class RemoteClientPlayerEntityMixin {

	@ModifyVariable(method = "lerpPositionAndAngles", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int pvpclient$interpolationSteps(int steps) {
		if (steps != InterpolationSteps.VANILLA || !ClientConfig.get(NetworkOptions.REDUCED_INTERPOLATION)) {
			return steps;
		}
		return InterpolationSteps.forJitter(NetStats.INSTANCE.jitterMillis());
	}
}
