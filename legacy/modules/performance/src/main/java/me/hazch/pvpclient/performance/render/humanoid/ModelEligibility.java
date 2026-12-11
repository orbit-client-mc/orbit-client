package me.hazch.pvpclient.performance.render.humanoid;

import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.client.render.model.Model;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.entity.Entity;

/**
 * Which humanoid subclasses {@link HumanoidBatch} may collect for armour: those that keep the humanoid or player render method
 * (the armour models of armour stands and zombies only change the pose in {@code setupAnimation}, which is plain math), made
 * of plain parts. A class that renders its own way, or a part of a subclass of {@link ModelPart}, would put GL
 * calls in the middle of the collection, so those stay vanilla.
 */
public final class ModelEligibility {

	private static final Class<?>[] RENDER_PARAMETERS = {
		Entity.class, float.class, float.class, float.class, float.class, float.class, float.class};

	private ModelEligibility() {
	}

	public static boolean batchable(Model model) {
		BatchableModel state = (BatchableModel) model;
		byte known = state.pvpclient$batchState();
		if (known == BatchableModel.UNKNOWN) {
			known = decide(model) ? BatchableModel.BATCHABLE : BatchableModel.VANILLA;
			state.pvpclient$setBatchState(known);
		}
		return known == BatchableModel.BATCHABLE;
	}

	private static boolean decide(Model model) {
		return keepsHumanoidRender(model.getClass()) && plainParts(model.parts);
	}

	/** Whether the class is a humanoid or player model and nothing between it and those overrides render. */
	static boolean keepsHumanoidRender(Class<?> type) {
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			if (c == HumanoidModel.class || c == PlayerModel.class) {
				return true;
			}
			if (c == Model.class || declaresRender(c)) {
				return false;
			}
		}
		return false;
	}

	private static boolean declaresRender(Class<?> type) {
		for (Method method : type.getDeclaredMethods()) {
			if (method.getReturnType() == void.class && java.util.Arrays.equals(method.getParameterTypes(), RENDER_PARAMETERS)) {
				return true;
			}
		}
		return false;
	}

	private static boolean plainParts(List<ModelPart> parts) {
		if (parts == null) {
			return false;
		}
		for (ModelPart part : parts) {
			if (part.getClass() != ModelPart.class) {
				return false;
			}
		}
		return true;
	}
}
