package me.hazch.pvpclient.pvp.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.pvp.movement.ToggleMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.KeyboardInput;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Toggle sneak, and the once-per-tick read of both toggle keys (see {@link ToggleMovement}). */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin {

	@Shadow
	@Final
	private GameOptions options;

	@Inject(method = "tick", at = @At("HEAD"))
	private void pvpclient$readToggles(CallbackInfo ci) {
		ToggleMovement.readPresses(options);
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/KeyBinding;isPressed()Z"))
	private boolean pvpclient$toggleSneak(KeyBinding key, Operation<Boolean> original) {
		boolean held = original.call(key);
		return key == options.sneakKey ? ToggleMovement.sneakDown(held, Minecraft.getInstance().screen != null) : held;
	}
}
