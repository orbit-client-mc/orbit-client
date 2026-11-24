package me.hazch.pvpclient.network.mixin.diag;

import com.google.common.util.concurrent.ListenableFuture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.network.diag.NetStats;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketUtils;
import net.minecraft.util.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Measures how long a packet handed from the network thread to the client's game thread waits in its queue
 * (vanilla runs that queue once per frame). Server-side hand-offs in singleplayer are left alone.
 */
@Mixin(PacketUtils.class)
abstract class PacketUtilsMixin {

	@WrapOperation(method = "ensureOnSameThread", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/util/BlockableEventLoop;executeTask(Ljava/lang/Runnable;)Lcom/google/common/util/concurrent/ListenableFuture;"))
	private static ListenableFuture<Object> pvpclient$timeQueue(BlockableEventLoop runner, Runnable task,
			Operation<ListenableFuture<Object>> original) {
		if (!(runner instanceof Minecraft)) {
			return original.call(runner, task);
		}
		long queued = System.nanoTime();
		Runnable timed = () -> {
			NetStats.INSTANCE.onQueued(System.nanoTime() - queued);
			task.run();
		};
		return original.call(runner, timed);
	}
}
