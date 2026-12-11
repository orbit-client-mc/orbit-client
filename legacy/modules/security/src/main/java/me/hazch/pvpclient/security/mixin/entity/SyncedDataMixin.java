package me.hazch.pvpclient.security.mixin.entity;

import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.security.SecurityLog;
import me.hazch.pvpclient.security.guard.SyncedDataFilter;
import net.minecraft.entity.data.SyncedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Drops metadata entries whose type differs from the registered one before vanilla applies them. Without
 * this, the wrong value type is stored and the next getter throws ClassCastException while the write lock
 * may still be held.
 */
@Mixin(SyncedData.class)
abstract class SyncedDataMixin {

	@Shadow
	@Final
	private Map<Integer, SyncedData.Entry> entries;

	// Explicit descriptor: SyncedData also has update(int, Object), which has no List argument.
	@ModifyVariable(method = "update(Ljava/util/List;)V", at = @At("HEAD"), argsOnly = true)
	private List<SyncedData.Entry> pvpclient$dropMismatchedTypes(List<SyncedData.Entry> incoming) {
		List<SyncedData.Entry> kept = SyncedDataFilter.keepMatchingTypes(
			incoming,
			SyncedData.Entry::getId,
			SyncedData.Entry::getType,
			id -> {
				SyncedData.Entry registered = entries.get(id);
				return registered == null ? null : registered.getType();
			}
		);
		if (kept != incoming) {
			SecurityLog.rejected("synced-data", "{} entity metadata entries with mismatched type", incoming.size() - kept.size());
		}
		return kept;
	}
}
