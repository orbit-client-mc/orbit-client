package me.hazch.pvpclient.performance.mixin.humanoid;

import me.hazch.pvpclient.performance.render.humanoid.BatchableModel;
import net.minecraft.client.render.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers on each model whether it can be batched, see {@link BatchableModel}. */
@Mixin(Model.class)
abstract class ModelBatchStateMixin implements BatchableModel {

	@Unique
	private byte pvpclient$batchState;

	@Override
	public byte pvpclient$batchState() {
		return pvpclient$batchState;
	}

	@Override
	public void pvpclient$setBatchState(byte state) {
		pvpclient$batchState = state;
	}
}
