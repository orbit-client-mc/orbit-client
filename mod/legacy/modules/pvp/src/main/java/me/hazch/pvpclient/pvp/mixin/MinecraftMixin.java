package me.hazch.pvpclient.pvp.mixin;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.module.ServerRestrictions;
import me.hazch.pvpclient.pvp.LegacyPvpOptions;
import me.hazch.pvpclient.pvp.input.KeyResync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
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
 * Also the game-loop half of "Menos input lag" (the camera half is in {@link GameRendererMixin}).
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {

	private static final int MISS_COOLDOWN_TICKS = 10;

	@Shadow
	public GameOptions options;

	/** Hit delay: the only 10s in doAttack are the two "missed, wait 10 ticks" cooldowns. */
	@ModifyConstant(method = "doAttack", constant = @Constant(intValue = MISS_COOLDOWN_TICKS))
	private int pvpclient$hitDelay(int ticks) {
		boolean remove = ClientConfig.get(LegacyPvpOptions.REMOVE_HIT_DELAY)
			&& !ServerRestrictions.isForbidden(ServerRestrictions.HIT_DELAY_REMOVAL);
		return remove ? 0 : ticks;
	}

	/** Clicks and keys that arrived while the last frame was presented are handled by this frame's ticks. */
	@Inject(method = "runGame", at = @At("HEAD"))
	private void pvpclient$pollBeforeTicks(CallbackInfo ci) {
		if (ClientConfig.get(LegacyPvpOptions.FRESH_INPUT) && Display.isCreated()) {
			Display.processMessages();
		}
	}

	/** Waits until the GPU has shown the frame, so the next one starts from the newest input. */
	@Inject(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateDisplay()V", shift = At.Shift.AFTER))
	private void pvpclient$flushFrame(CallbackInfo ci) {
		if (ClientConfig.get(LegacyPvpOptions.FRESH_INPUT) && ClientConfig.get(LegacyPvpOptions.FLUSH_FRAMES)) {
			GL11.glFinish();
		}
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
