package me.hazch.pvpclient.visual.animation;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import me.hazch.pvpclient.visual.mixin.LivingEntityAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.world.HitResult;

/**
 * 1.7 let you hold attack on a block while blocking or eating and the arm kept swinging. 1.8 ignores attack
 * while an item is used. This plays the swing locally only (no packet), so the server sees exactly what
 * vanilla sends.
 */
public final class UseSwing {

	private UseSwing() {
	}

	/** Client tick. */
	public static void tick(Minecraft minecraft) {
		LocalClientPlayerEntity player = minecraft.player;
		if (player == null || minecraft.screen != null || !player.hasItemInUse()
			|| !ClientConfig.get(LegacyVisualOptions.OLD_ANIMATIONS) || !ClientConfig.get(LegacyVisualOptions.OLD_SWING_WHILE_USING)
			|| !minecraft.options.attackKey.isPressed()) {
			return;
		}
		HitResult target = minecraft.crosshairTarget;
		if (target == null || target.type != HitResult.Type.BLOCK) {
			return;
		}
		int duration = ((LivingEntityAccessor) player).pvpclient$armSwingDuration();
		if (OldAnimations.canRestartSwing(player.armSwinging, player.armSwingingTicks, duration)) {
			player.armSwingingTicks = -1;
			player.armSwinging = true;
		}
	}
}
