package me.hazch.pvpclient.pvp.mixin;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.pvp.PvpOptions;
import me.hazch.pvpclient.pvp.input.KeyResync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restores held movement keys when the game regains focus after a screen closes (see {@link KeyResync}).
 * Attack and use are left alone, so closing the inventory with a mouse button held never fires an action.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	private static final int MISS_COOLDOWN_TICKS = 10;

	@Shadow
	public GameOptions options;

	/** Hit delay: the only 10s in doAttack are the two "missed, wait 10 ticks" cooldowns. */
	@ModifyConstant(method = "doAttack", constant = @Constant(intValue = MISS_COOLDOWN_TICKS))
	private int pvpclient$hitDelay(int ticks) {
		return ClientConfig.get(PvpOptions.REMOVE_HIT_DELAY) ? 0 : ticks;
	}

	// The attackCooldown write only happens on the path where focus is actually regained.
	@Inject(method = "lockMouse", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;attackCooldown:I"))
	private void pvpclient$resyncMovementKeys(CallbackInfo ci) {
		List<KeyBinding> movement = List.of(
			options.forwardKey, options.backKey, options.leftKey, options.rightKey,
			options.jumpKey, options.sneakKey, options.sprintKey
		);
		KeyResync.resync(movement, KeyBinding::getKeyCode, Keyboard::isKeyDown, Mouse::isButtonDown,
			(binding, down) -> ((KeyBindingAccessor) binding).pvpclient$setPressed(down));
	}
}
