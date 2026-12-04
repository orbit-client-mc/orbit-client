package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.sound.system.SoundManager;
import net.minecraft.client.resource.manager.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code SoundManager} for the reload log, see {@link ReloadTimes}. */
@Mixin(SoundManager.class)
abstract class ReloadSoundsMixin {

	@WrapMethod(method = "reload(Lnet/minecraft/client/resource/manager/ResourceManager;)V")
	private void pvpclient$timeReload(ResourceManager manager, Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call(manager);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.SOUNDS, System.nanoTime() - started);
		}
	}
}
