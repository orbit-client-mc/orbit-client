package me.hazch.pvpclient.mixin;

import java.util.Queue;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.network.diag.NetMeasuring;
import me.hazch.pvpclient.network.diag.NetStats;
import me.hazch.pvpclient.network.diag.QueueClock;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Measures how long a packet handed from the network thread to the client's game thread waits in its queue (the
 * game runs that queue once per tick), while the diagnostics are shown. Adding and noting the time, and taking and
 * measuring, happen under the clock's lock, so each packet gets its own time. The integrated server's queue is left
 * alone. While nothing is shown both hooks cost one volatile read.
 */
@Mixin(PacketProcessor.class)
abstract class NetDiagPacketQueueMixin {

	@WrapOperation(method = "scheduleIfPossible", at = @At(value = "INVOKE",
		target = "Ljava/util/Queue;add(Ljava/lang/Object;)Z"))
	private boolean pvpclient$noteQueued(Queue<Object> queue, Object entry, Operation<Boolean> original) {
		if (!NetMeasuring.isActive() || !pvpclient$isClients()) {
			return original.call(queue, entry);
		}
		QueueClock clock = QueueClock.INSTANCE;
		synchronized (clock) {
			// Checked again under the lock: turning off clears the clock under it, and must leave nothing behind.
			if (NetMeasuring.isActive()) {
				clock.queued(entry, System.nanoTime());
			}
			return original.call(queue, entry);
		}
	}

	@WrapOperation(method = "processQueuedPackets", at = @At(value = "INVOKE",
		target = "Ljava/util/Queue;poll()Ljava/lang/Object;"))
	private Object pvpclient$measureWait(Queue<Object> queue, Operation<Object> original) {
		if (!NetMeasuring.isActive() || !pvpclient$isClients()) {
			return original.call(queue);
		}
		QueueClock clock = QueueClock.INSTANCE;
		long waited;
		Object entry;
		synchronized (clock) {
			entry = original.call(queue);
			waited = entry == null ? QueueClock.UNKNOWN : clock.taken(entry, System.nanoTime());
		}
		if (waited != QueueClock.UNKNOWN) {
			NetStats.INSTANCE.onQueued(waited);
		}
		return entry;
	}

	@Unique
	private boolean pvpclient$isClients() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.packetProcessor() == (Object) this;
	}
}
