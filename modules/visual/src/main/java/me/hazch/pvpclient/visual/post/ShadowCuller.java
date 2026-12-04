package me.hazch.pvpclient.visual.post;

import net.minecraft.client.render.Culler;
import net.minecraft.util.math.Box;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/**
 * What the game asks "is this box in view?" with, answering for the shadow map's view and not the camera's: an entity behind the
 * player, or off to the side, casts a shadow into the picture all the same.
 *
 * <p>The box of an entity is in the world; the view is taken from the eyes of the camera, so the box is moved by the eyes first.
 * Models stick out of their boxes (wings, arms, a swung weapon), hence {@code margin}.
 */
final class ShadowCuller implements Culler {

	private final FrustumIntersection frustum;
	private final double eyeX;
	private final double eyeY;
	private final double eyeZ;
	private final float margin;

	/** @param viewProjection the shadow camera's projection times its view, 16 floats, for positions relative to the eyes */
	ShadowCuller(float[] viewProjection, double eyeX, double eyeY, double eyeZ, float margin) {
		this.frustum = new FrustumIntersection(new Matrix4f().set(viewProjection));
		this.eyeX = eyeX;
		this.eyeY = eyeY;
		this.eyeZ = eyeZ;
		this.margin = margin;
	}

	@Override
	public boolean isVisible(Box shape) {
		return frustum.testAab(
			(float) (shape.minX - eyeX) - margin, (float) (shape.minY - eyeY) - margin, (float) (shape.minZ - eyeZ) - margin,
			(float) (shape.maxX - eyeX) + margin, (float) (shape.maxY - eyeY) + margin, (float) (shape.maxZ - eyeZ) + margin);
	}

	/** The view is the shadow camera's and does not follow the one the game prepares its own culler with. */
	@Override
	public void prepare(double offsetX, double offsetY, double offsetZ) {
		// Nothing to do: the eyes this was made with are the origin.
	}
}
