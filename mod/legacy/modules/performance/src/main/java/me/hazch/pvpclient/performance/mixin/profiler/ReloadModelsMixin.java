package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.resource.model.ModelManager;
import net.minecraft.client.resource.manager.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code ModelManager} for the reload log, see {@link ReloadTimes}. */
@Mixin(ModelManager.class)
abstract class ReloadModelsMixin {

	@WrapMethod(method = "reload(Lnet/minecraft/client/resource/manager/ResourceManager;)V")
	private void pvpclient$timeReload(ResourceManager manager, Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call(manager);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.MODELS, System.nanoTime() - started);
		}
	}
}
