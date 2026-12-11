package me.hazch.pvpclient.performance.mixin.gui;

import java.util.List;

import com.google.common.collect.Ordering;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.performance.cache.ClientTicks;
import me.hazch.pvpclient.performance.cache.KeyedCache;
import net.minecraft.client.gui.overlay.PlayerTabOverlay;
import net.minecraft.client.network.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * While Tab is held, vanilla sorts every online player (by team, then name) on every frame. The player list
 * only changes through packets, so the sorted copy is reused for the rest of the client tick. Vanilla only
 * reads the list (sub-list view and iteration), so sharing it between frames is safe.
 */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {

	@Unique
	private final KeyedCache<Long, List<PlayerInfo>> pvpclient$sorted = new KeyedCache<>();

	@WrapOperation(
		method = "render",
		at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;", remap = false)
	)
	private List<PlayerInfo> pvpclient$sortOncePerTick(Ordering<PlayerInfo> ordering, Iterable<PlayerInfo> players,
		Operation<List<PlayerInfo>> original) {
		return pvpclient$sorted.get(ClientTicks.current(), () -> original.call(ordering, players));
	}
}
