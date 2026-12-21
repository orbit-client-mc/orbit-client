package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.pvp.movement.AlwaysSprint;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The sprint key as the movement code sees it each tick (see {@link AlwaysSprint}). */
@Mixin(KeyboardInput.class)
abstract class AlwaysSprintMixin {

	@ModifyArg(method = "tick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;<init>(ZZZZZZZ)V"), index = 6)
	private boolean pvpclient$alwaysSprint(boolean sprintDown) {
		return AlwaysSprint.sprintDown(sprintDown);
	}
}
