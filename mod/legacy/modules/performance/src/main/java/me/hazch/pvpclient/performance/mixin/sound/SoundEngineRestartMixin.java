package me.hazch.pvpclient.performance.mixin.sound;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.sound.SoundRestarts;
import net.minecraft.client.sound.system.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import paulscode.sound.SoundSystem;

/** A resource reload restarts the sound engine in the background, see {@link SoundRestarts}. */
@Mixin(SoundEngine.class)
abstract class SoundEngineRestartMixin {

	@Shadow
	private boolean started;

	@Shadow
	public abstract void stop();

	@Shadow
	private void start() {
		throw new AssertionError();
	}

	@WrapMethod(method = "reload()V")
	private void pvpclient$restartInBackground(Operation<Void> original) {
		SoundRestarts.awaitIdle();
		SoundSystem old = started ? SoundRestarts.system(this) : null;
		if (old == null) {
			original.call();
			return;
		}
		stop();
		started = false;
		SoundRestarts.restart(old, this::start, () -> started);
	}
}
