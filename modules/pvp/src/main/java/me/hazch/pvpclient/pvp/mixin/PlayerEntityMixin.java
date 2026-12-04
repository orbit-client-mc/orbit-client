package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.movement.FlySpeed;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerAbilities;
import net.minecraft.entity.living.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Horizontal flight speed (see {@link FlySpeed}). */
@Mixin(PlayerEntity.class)
abstract class PlayerEntityMixin {

	@WrapOperation(method = "moveRelative", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/entity/living/player/PlayerAbilities;getFlySpeed()F"))
	private float pvpclient$flySpeed(PlayerAbilities abilities, Operation<Float> original) {
		float base = original.call(abilities);
		// Only the player being played: the integrated server's players run this class too.
		return (Object) this instanceof LocalClientPlayerEntity ? FlySpeed.read(base) : base;
	}
}
