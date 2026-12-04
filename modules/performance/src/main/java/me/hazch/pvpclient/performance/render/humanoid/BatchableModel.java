package me.hazch.pvpclient.performance.render.humanoid;

/** Per model instance: whether {@link HumanoidBatch} may collect its renders, worked out once (see {@link ModelEligibility}). */
public interface BatchableModel {

	byte UNKNOWN = 0;
	byte BATCHABLE = 1;
	byte VANILLA = 2;

	byte pvpclient$batchState();

	void pvpclient$setBatchState(byte state);
}
