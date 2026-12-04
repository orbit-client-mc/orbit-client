package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.resource.manager.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code TextureManager} for the reload log, see {@link ReloadTimes}. */
@Mixin(TextureManager.class)
abstract class ReloadTexturesMixin {

	@WrapMethod(method = "reload(Lnet/minecraft/client/resource/manager/ResourceManager;)V")
	private void pvpclient$timeReload(ResourceManager manager, Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call(manager);
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.TEXTURES, System.nanoTime() - started);
		}
	}
}
