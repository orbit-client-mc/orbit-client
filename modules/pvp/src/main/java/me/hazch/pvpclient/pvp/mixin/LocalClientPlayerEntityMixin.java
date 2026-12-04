package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.movement.FlySpeed;
import me.hazch.pvpclient.pvp.movement.ToggleMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.entity.living.player.PlayerAbilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Toggle sprint: vanilla still decides when sprinting may start (food, forward key, item in use, blindness). */
@Mixin(LocalClientPlayerEntity.class)
abstract class LocalClientPlayerEntityMixin {

	@WrapOperation(method = "mobTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/KeyBinding;isPressed()Z"))
	private boolean pvpclient$toggleSprint(KeyBinding key, Operation<Boolean> original) {
		boolean held = original.call(key);
		return key == Minecraft.getInstance().options.sprintKey ? ToggleMovement.sprintDown(held) : held;
	}

	/** Vertical flight speed, up and down (see {@link FlySpeed}). */
	@WrapOperation(method = "mobTick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/entity/living/player/PlayerAbilities;getFlySpeed()F"))
	private float pvpclient$verticalFlySpeed(PlayerAbilities abilities, Operation<Float> original) {
		return FlySpeed.read(original.call(abilities));
	}
}
