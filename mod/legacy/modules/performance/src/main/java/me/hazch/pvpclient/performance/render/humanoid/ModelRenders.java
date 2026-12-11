package me.hazch.pvpclient.performance.render.humanoid;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;

/** The shared body of the {@code Model.render} call-site wraps (outside the mixin package, which Mixin will not let code load). */
public final class ModelRenders {

	private ModelRenders() {
	}

	/** @param subclasses see {@link HumanoidBatch#begin} */
	public static void render(Model model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch,
		float scale, boolean subclasses, Operation<Void> original) {
		if (HumanoidBatch.redraw(model)) {
			return;
		}
		if (!HumanoidBatch.begin(model, subclasses)) {
			original.call(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch, scale);
			return;
		}
		boolean done = false;
		try {
			original.call(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch, scale);
			done = true;
		} finally {
			if (done) {
				HumanoidBatch.end(model);
			} else {
				HumanoidBatch.abort();
			}
		}
	}
}
