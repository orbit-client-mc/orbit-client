package me.hazch.pvpclient.network.mixin;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.network.NetworkOptions;
import me.hazch.pvpclient.network.diag.NetStats;
import me.hazch.pvpclient.network.interpolation.InterpolationSteps;
import me.hazch.pvpclient.network.interpolation.UpdateCadence;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Other players' interpolation length follows the measured jitter and how often the server sends each one's
 * position, when the option is on (off by default).
 */
@Mixin(RemoteClientPlayerEntity.class)
abstract class RemoteClientPlayerEntityMixin {

	@Unique
	private final UpdateCadence pvpclient$cadence = new UpdateCadence();

	@ModifyVariable(method = "lerpPositionAndAngles", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int pvpclient$interpolationSteps(int steps) {
		if (steps != InterpolationSteps.VANILLA || !ClientConfig.get(NetworkOptions.REDUCED_INTERPOLATION)) {
			return steps;
		}
		int cadence = pvpclient$cadence.onUpdate(((Entity) (Object) this).ticks);
		return InterpolationSteps.of(NetStats.INSTANCE.jitterMillis(), cadence);
	}
}
