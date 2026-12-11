package me.hazch.pvpclient.performance.mixin.profiler;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.hazch.pvpclient.performance.profiler.ReloadTimes;
import net.minecraft.client.render.model.block.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;

/** Times {@code ModelBakery} for the reload log, see {@link ReloadTimes}. */
@Mixin(ModelBakery.class)
abstract class ReloadBakeryMixin {

	@WrapMethod(method = "loadModels()V")
	private void pvpclient$timeFiles(Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call();
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.MODEL_FILES, System.nanoTime() - started);
		}
	}

	@WrapMethod(method = "generateItemModels()V")
	private void pvpclient$timeItemModels(Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call();
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.ITEM_MODELS, System.nanoTime() - started);
		}
	}

	@WrapMethod(method = "bakeItemModels()V")
	private void pvpclient$timeBakeItems(Operation<Void> original) {
		long started = System.nanoTime();
		try {
			original.call();
		} finally {
			ReloadTimes.add(ReloadTimes.Stage.BAKE_ITEMS, System.nanoTime() - started);
		}
	}
}
