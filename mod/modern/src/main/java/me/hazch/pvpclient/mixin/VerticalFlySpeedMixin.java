package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.movement.FlySpeed;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vertical flight speed, up and down (see {@link FlySpeed}). */
@Mixin(LocalPlayer.class)
abstract class VerticalFlySpeedMixin {

	@WrapOperation(method = "aiStep",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float pvpclient$verticalFlySpeed(Abilities abilities, Operation<Float> original) {
		return FlySpeed.read(original.call(abilities));
	}
}
