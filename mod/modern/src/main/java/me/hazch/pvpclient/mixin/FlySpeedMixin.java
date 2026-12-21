package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.movement.FlySpeed;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Horizontal flight speed, walking and sprinting (see {@link FlySpeed}). */
@Mixin(Player.class)
abstract class FlySpeedMixin {

	@WrapOperation(method = "getFlyingSpeed()F",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float pvpclient$flySpeed(Abilities abilities, Operation<Float> original) {
		float base = original.call(abilities);
		// Only the player being played: the integrated server's players run this class too.
		return (Object) this instanceof LocalPlayer ? FlySpeed.read(base) : base;
	}
}
