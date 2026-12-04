package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** A pack switch from the game: the stages inside it are logged when it ends, see {@link ReloadTimes}. */
@Mixin(Minecraft.class)
abstract class ReloadTotalMixin {

	@WrapMethod(method = "reloadResources()V")
	private void pvpclient$timeReload(Operation<Void> original) {
		long started = System.nanoTime();
		ReloadTimes.begin();
		try {
			original.call();
		} finally {
			ReloadTimes.end(System.nanoTime() - started);
		}
	}
}
