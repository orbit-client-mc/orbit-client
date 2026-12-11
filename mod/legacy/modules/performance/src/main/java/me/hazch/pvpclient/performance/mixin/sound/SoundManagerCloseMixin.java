package me.hazch.pvpclient.performance.mixin.sound;

import me.hazch.pvpclient.performance.sound.SoundRestarts;
import net.minecraft.client.sound.system.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game is closing: a sound restart still in flight must not start a new sound system. */
@Mixin(SoundManager.class)
abstract class SoundManagerCloseMixin {

	@Inject(method = "close()V", at = @At("HEAD"))
	private void pvpclient$noRestartAfterClose(CallbackInfo info) {
		SoundRestarts.shutDown();
	}
}
