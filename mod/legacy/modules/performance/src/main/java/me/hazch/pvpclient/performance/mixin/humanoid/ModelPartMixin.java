package me.hazch.pvpclient.performance.mixin.humanoid;

import java.util.List;

import me.hazch.pvpclient.performance.render.humanoid.HumanoidBatch;
import me.hazch.pvpclient.performance.render.humanoid.PartGeometry;
import me.hazch.pvpclient.performance.render.humanoid.SoftwareMatrix;
import net.minecraft.client.render.model.Box;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * A part rendered while a humanoid batch collects (see {@link HumanoidBatch}) goes into it, placed by the same steps as
 * vanilla's GL calls on the batch's matrix; otherwise this is vanilla's code, call for call.
 *
 * <p>An overwrite rather than an inject: this runs for every part of every model every frame, and a cancellable inject
 * would allocate its callback info each time.
 */
@Mixin(ModelPart.class)
abstract class ModelPartMixin {

	private static final float DEGREES_PER_RADIAN = 180.0F / (float) Math.PI;

	@Shadow
	public float x;
	@Shadow
	public float y;
	@Shadow
	public float z;
	@Shadow
	public float rotationX;
	@Shadow
	public float rotationY;
	@Shadow
	public float rotationZ;
	@Shadow
	private boolean compiled;
	@Shadow
	private int glList;
	@Shadow
	public boolean visible;
	@Shadow
	public boolean invisible;
	@Shadow
	public List<Box> boxes;
	@Shadow
	public List<ModelPart> children;
	@Shadow
	public float translateX;
	@Shadow
	public float translateY;
	@Shadow
	public float translateZ;

	/** This part's vertices for the batch, built on first use at {@link #pvpclient$geometryScale}. */
	@Unique
	private float[] pvpclient$geometry;
	@Unique
	private float pvpclient$geometryScale;

	@Shadow
	private void compile(float scale) {
		throw new AssertionError();
	}

	/**
	 * @author hazch
	 * @reason parts of a batched humanoid go to the batch, see the class comment
	 */
	@Overwrite
	public void render(float scale) {
		if (invisible || !visible) {
			return;
		}
		if (HumanoidBatch.isCapturing()) {
			pvpclient$collect(scale);
			return;
		}
		if (!compiled) {
			compile(scale);
		}
		GlStateManager.translatef(translateX, translateY, translateZ);
		if (rotationX != 0.0F || rotationY != 0.0F || rotationZ != 0.0F) {
			GlStateManager.pushMatrix();
			GlStateManager.translatef(x * scale, y * scale, z * scale);
			if (rotationZ != 0.0F) {
				GlStateManager.rotatef(rotationZ * DEGREES_PER_RADIAN, 0.0F, 0.0F, 1.0F);
			}
			if (rotationY != 0.0F) {
				GlStateManager.rotatef(rotationY * DEGREES_PER_RADIAN, 0.0F, 1.0F, 0.0F);
			}
			if (rotationX != 0.0F) {
				GlStateManager.rotatef(rotationX * DEGREES_PER_RADIAN, 1.0F, 0.0F, 0.0F);
			}
			GlStateManager.callList(glList);
			pvpclient$children(scale);
			GlStateManager.popMatrix();
		} else if (x == 0.0F && y == 0.0F && z == 0.0F) {
			GlStateManager.callList(glList);
			pvpclient$children(scale);
		} else {
			GlStateManager.translatef(x * scale, y * scale, z * scale);
			GlStateManager.callList(glList);
			pvpclient$children(scale);
			GlStateManager.translatef(-x * scale, -y * scale, -z * scale);
		}
		GlStateManager.translatef(-translateX, -translateY, -translateZ);
	}

	/** Vanilla's steps on the batch's matrix, the display list replaced by the part's vertices. */
	@Unique
	private void pvpclient$collect(float scale) {
		SoftwareMatrix matrix = HumanoidBatch.matrix();
		float[] geometry = pvpclient$geometry;
		if (geometry == null || pvpclient$geometryScale != scale) {
			geometry = PartGeometry.of(boxes, scale);
			pvpclient$geometry = geometry;
			pvpclient$geometryScale = scale;
		}
		matrix.translate(translateX, translateY, translateZ);
		if (rotationX != 0.0F || rotationY != 0.0F || rotationZ != 0.0F) {
			matrix.push();
			matrix.translate(x * scale, y * scale, z * scale);
			if (rotationZ != 0.0F) {
				matrix.rotate(rotationZ * DEGREES_PER_RADIAN, 0.0F, 0.0F, 1.0F);
			}
			if (rotationY != 0.0F) {
				matrix.rotate(rotationY * DEGREES_PER_RADIAN, 0.0F, 1.0F, 0.0F);
			}
			if (rotationX != 0.0F) {
				matrix.rotate(rotationX * DEGREES_PER_RADIAN, 1.0F, 0.0F, 0.0F);
			}
			HumanoidBatch.emit(geometry);
			pvpclient$children(scale);
			matrix.pop();
		} else if (x == 0.0F && y == 0.0F && z == 0.0F) {
			HumanoidBatch.emit(geometry);
			pvpclient$children(scale);
		} else {
			matrix.translate(x * scale, y * scale, z * scale);
			HumanoidBatch.emit(geometry);
			pvpclient$children(scale);
			matrix.translate(-x * scale, -y * scale, -z * scale);
		}
		matrix.translate(-translateX, -translateY, -translateZ);
	}

	@Unique
	private void pvpclient$children(float scale) {
		List<ModelPart> parts = children;
		if (parts != null) {
			for (int i = 0; i < parts.size(); i++) {
				parts.get(i).render(scale);
			}
		}
	}
}
