package me.hazch.pvpclient.shader.uniform;

import java.util.Map;
import me.hazch.pvpclient.shader.program.PackConstants;
import me.hazch.pvpclient.shader.shadow.ShadowView;

/**
 * What the game knows about the frame being drawn, which the uniforms are worked out from. Matrices are 16 floats,
 * column-major; the arrays are copied in and out.
 *
 * @param width              size of the picture in pixels
 * @param height             size of the picture in pixels
 * @param projection         the world's projection matrix this frame
 * @param modelView          the world's camera matrix this frame
 * @param previousProjection the projection of the frame before
 * @param previousModelView  the camera matrix of the frame before
 * @param clock              the time counters
 * @param worldTime          the world's time in ticks, not wrapped
 * @param environment        the weather, the light and the camera's place in the world
 * @param constants          the numbers the pack declared for the renderer (sun tilt, shadow distance...)
 * @param custom             the values of the uniforms the pack defines in {@code shaders.properties}, by name
 * @param shadowView         the shadow camera the shadow map in the texture was drawn from, seen from the camera's place now; null when
 *                           there is none to tell (the uniforms then describe this frame's own shadow camera)
 */
public record FrameState(
	int width, int height,
	float[] projection, float[] modelView, float[] previousProjection, float[] previousModelView,
	FrameClock clock, long worldTime, Environment environment, PackConstants constants,
	Map<String, UniformValue> custom, ShadowView shadowView) {

	/** A frame whose shadow map, if any, was drawn from this frame's own camera. */
	public FrameState(int width, int height, float[] projection, float[] modelView, float[] previousProjection,
			float[] previousModelView, FrameClock clock, long worldTime, Environment environment, PackConstants constants,
			Map<String, UniformValue> custom) {
		this(width, height, projection, modelView, previousProjection, previousModelView, clock, worldTime, environment, constants,
			custom, null);
	}

	/** A frame of a pack that defines no uniforms of its own. */
	public FrameState(int width, int height, float[] projection, float[] modelView, float[] previousProjection,
			float[] previousModelView, FrameClock clock, long worldTime, Environment environment, PackConstants constants) {
		this(width, height, projection, modelView, previousProjection, previousModelView, clock, worldTime, environment, constants,
			Map.of());
	}

	/** A frame with nothing known about the world around the camera, and a pack that declares nothing. */
	public FrameState(int width, int height, float[] projection, float[] modelView, float[] previousProjection,
			float[] previousModelView, FrameClock clock, long worldTime) {
		this(width, height, projection, modelView, previousProjection, previousModelView, clock, worldTime,
			Environment.NEUTRAL, PackConstants.defaults());
	}

	public FrameState {
		projection = checked(projection);
		modelView = checked(modelView);
		previousProjection = checked(previousProjection);
		previousModelView = checked(previousModelView);
		custom = Map.copyOf(custom);
	}

	@Override
	public float[] projection() {
		return projection.clone();
	}

	@Override
	public float[] modelView() {
		return modelView.clone();
	}

	@Override
	public float[] previousProjection() {
		return previousProjection.clone();
	}

	@Override
	public float[] previousModelView() {
		return previousModelView.clone();
	}

	private static float[] checked(float[] matrix) {
		if (matrix.length != MatrixMath.SIZE) {
			throw new IllegalArgumentException("A 4x4 matrix has 16 values, not " + matrix.length);
		}
		return matrix.clone();
	}
}
