package me.hazch.pvpclient.shader.uniform;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import me.hazch.pvpclient.shader.program.PackConstants;
import me.hazch.pvpclient.shader.shadow.ShadowView;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfFloat;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfIVec2;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfInt;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfMat4;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfVec3;
import me.hazch.pvpclient.shader.uniform.UniformValue.OfVec4;

/**
 * The values of the uniforms a pack's programs can read, by name. A program uses the ones it declares; the rest are
 * ignored, and a name missing here stays at the zero the driver starts it with.
 */
public final class Uniforms {

	private static final int MATRIX_SIDE = 4;

	/** Ticks in a Minecraft day. */
	private static final long DAY_TICKS = 24_000L;
	/** Light levels go from 0 to 15; the eye brightness uniforms report them in sixteenths of that range plus one: 0 to 240. */
	private static final int LIGHT_STEP = 16;
	/** This version of the game has no darkness effect, so the strength of it is always nothing. */
	private static final float NO_DARKNESS = 0.0F;
	private static final int PRECIPITATION_NONE = 0;
	private static final int PRECIPITATION_RAIN = 1;
	private static final int PRECIPITATION_SNOW = 2;
	/** Below this temperature a biome snows instead of raining, as the game decides it. */
	private static final float SNOW_BELOW_TEMPERATURE = 0.15F;

	private static final Set<String> RESERVED = computedNames();

	private Uniforms() {
	}

	private static Set<String> computedNames() {
		float[] identity = MatrixMath.identity();
		Set<String> names = new java.util.HashSet<>(
			compute(new FrameState(1, 1, identity, identity, identity, identity, FrameClock.START, 0L)).keySet());
		names.add("atlasSize");
		return Set.copyOf(names);
	}

	public static Map<String, UniformValue> compute(FrameState frame) {
		Map<String, UniformValue> uniforms = new HashMap<>();
		float[] projection = frame.projection();
		float[] modelView = frame.modelView();
		float[] nearFar = MatrixMath.nearFar(projection);

		uniforms.put("viewWidth", new OfFloat(frame.width()));
		uniforms.put("viewHeight", new OfFloat(frame.height()));
		uniforms.put("aspectRatio", new OfFloat(frame.height() == 0 ? 1.0F : (float) frame.width() / frame.height()));
		uniforms.put("near", new OfFloat(nearFar[0]));
		uniforms.put("far", new OfFloat(nearFar[1]));

		uniforms.put("frameTimeCounter", new OfFloat(frame.clock().timeCounter()));
		uniforms.put("frameTime", new OfFloat(frame.clock().frameTime()));
		uniforms.put("frameCounter", new OfInt(frame.clock().frames()));
		uniforms.put("worldTime", new OfInt((int) (frame.worldTime() % DAY_TICKS)));
		uniforms.put("worldDay", new OfInt((int) (frame.worldTime() / DAY_TICKS)));

		uniforms.put("gbufferProjection", new OfMat4(projection));
		uniforms.put("gbufferProjectionInverse", new OfMat4(MatrixMath.invert(projection)));
		uniforms.put("gbufferModelView", new OfMat4(modelView));
		uniforms.put("gbufferModelViewInverse", new OfMat4(MatrixMath.invert(modelView)));
		uniforms.put("gbufferPreviousProjection", new OfMat4(frame.previousProjection()));
		uniforms.put("gbufferPreviousModelView", new OfMat4(frame.previousModelView()));

		uniforms.putAll(frame.custom());
		putEnvironment(uniforms, frame.environment());
		putCelestial(uniforms, frame.environment(), frame.constants(), modelView, frame.shadowView());
		putEntityDefaults(uniforms);
		return uniforms;
	}

	/**
	 * The numbers an expression in {@code shaders.properties} can read, by name: the scalars among the uniforms, and the parts of
	 * the vectors ({@code cameraPosition.y}), plus the biome. The matrices of the camera are not known before the world is drawn,
	 * so what depends on them (the sun, the moon and up in view space, {@code sunPosition.x}) is worked out from the {@code modelView}
	 * the frame is given, which then is only the turn of the player's view; the matrices themselves are not values expressions know.
	 */
	public static Map<String, Double> scalars(FrameState frame) {
		Environment environment = frame.environment();
		Map<String, Double> scalars = new LinkedHashMap<>();
		scalars.put("viewWidth", (double) frame.width());
		scalars.put("viewHeight", (double) frame.height());
		scalars.put("aspectRatio", frame.height() == 0 ? 1.0 : (double) frame.width() / frame.height());
		scalars.put("frameTimeCounter", (double) frame.clock().timeCounter());
		scalars.put("frameTime", (double) frame.clock().frameTime());
		scalars.put("frameCounter", (double) frame.clock().frames());
		scalars.put("worldTime", (double) (frame.worldTime() % DAY_TICKS));
		scalars.put("worldDay", (double) (frame.worldTime() / DAY_TICKS));
		putParts(scalars, "cameraPosition", (float) environment.cameraX(), (float) environment.cameraY(), (float) environment.cameraZ());
		putParts(scalars, "previousCameraPosition", (float) environment.previousCameraX(), (float) environment.previousCameraY(),
			(float) environment.previousCameraZ());
		scalars.put("eyeBrightness.x", (double) environment.eyeBlockLight() * LIGHT_STEP);
		scalars.put("eyeBrightness.y", (double) environment.eyeSkyLight() * LIGHT_STEP);
		scalars.put("eyeBrightnessSmooth.x", (double) Math.round(environment.eyeBlockLightSmooth() * LIGHT_STEP));
		scalars.put("eyeBrightnessSmooth.y", (double) Math.round(environment.eyeSkyLightSmooth() * LIGHT_STEP));
		scalars.put("isEyeInWater", (double) environment.eyeFluid());
		scalars.put("rainStrength", (double) environment.rain());
		scalars.put("thunderStrength", (double) environment.thunder());
		scalars.put("wetness", (double) environment.wetness());
		scalars.put("nightVision", (double) environment.nightVision());
		scalars.put("blindness", (double) environment.blindness());
		scalars.put("screenBrightness", (double) environment.screenBrightness());
		scalars.put("centerDepthSmooth", (double) environment.centerDepthSmooth());
		scalars.put("moonPhase", (double) environment.moonPhase());
		Celestial sky = Celestial.of(environment.skyAngle(), frame.constants().sunPathRotation(), frame.modelView());
		scalars.put("sunAngle", (double) sky.sunAngle());
		scalars.put("shadowAngle", (double) sky.shadowAngle());
		putParts(scalars, "sunPosition", sky.sunPosition());
		putParts(scalars, "moonPosition", sky.moonPosition());
		putParts(scalars, "shadowLightPosition", sky.shadowLightPosition());
		putParts(scalars, "upPosition", sky.upPosition());
		putElements(scalars, "gbufferProjection", frame.projection());
		putElements(scalars, "gbufferProjectionInverse", MatrixMath.invert(frame.projection()));
		putElements(scalars, "gbufferModelView", frame.modelView());
		putElements(scalars, "gbufferModelViewInverse", MatrixMath.invert(frame.modelView()));
		scalars.put("biome", (double) environment.biome());
		scalars.put("temperature", (double) environment.temperature());
		scalars.put("rainfall", (double) environment.rainfall());
		scalars.put("eyeAltitude", environment.cameraY());
		scalars.put("biome_precipitation", (double) precipitation(environment));
		scalars.put("darknessFactor", (double) NO_DARKNESS);
		scalars.put("darknessLightFactor", (double) NO_DARKNESS);
		return scalars;
	}

	/** Every name {@link #compute} gives a value to: a pack's own uniform may not have one of them. */
	public static Set<String> reservedNames() {
		return RESERVED;
	}

	/** The names {@link #scalars} gives values to. */
	public static Set<String> scalarNames() {
		float[] identity = MatrixMath.identity();
		return Set.copyOf(scalars(new FrameState(1, 1, identity, identity, identity, identity, FrameClock.START, 0L)).keySet());
	}

	/** What falls in the biome of the camera: 0 nothing (it never rains there), 1 rain, 2 snow. */
	static int precipitation(Environment environment) {
		if (!(environment.rainfall() > 0.0F)) {
			return PRECIPITATION_NONE;
		}
		return environment.temperature() < SNOW_BELOW_TEMPERATURE ? PRECIPITATION_SNOW : PRECIPITATION_RAIN;
	}

	/** The numbers of a matrix as {@code name.column.row}, the way a pack's expression reads them ({@code gbufferProjection.1.1}). */
	private static void putElements(Map<String, Double> scalars, String name, float[] matrix) {
		for (int column = 0; column < MATRIX_SIDE; column++) {
			for (int row = 0; row < MATRIX_SIDE; row++) {
				scalars.put(name + "." + column + "." + row, (double) matrix[column * MATRIX_SIDE + row]);
			}
		}
	}

	private static void putParts(Map<String, Double> scalars, String name, float[] xyz) {
		putParts(scalars, name, xyz[0], xyz[1], xyz[2]);
	}

	private static void putParts(Map<String, Double> scalars, String name, float x, float y, float z) {
		scalars.put(name + ".x", (double) x);
		scalars.put(name + ".y", (double) y);
		scalars.put(name + ".z", (double) z);
	}

	private static void putEnvironment(Map<String, UniformValue> uniforms, Environment environment) {
		uniforms.put("cameraPosition", new OfVec3((float) environment.cameraX(), (float) environment.cameraY(), (float) environment.cameraZ()));
		uniforms.put("previousCameraPosition", new OfVec3((float) environment.previousCameraX(), (float) environment.previousCameraY(),
			(float) environment.previousCameraZ()));

		uniforms.put("eyeBrightness", new OfIVec2(environment.eyeBlockLight() * LIGHT_STEP, environment.eyeSkyLight() * LIGHT_STEP));
		uniforms.put("eyeBrightnessSmooth", new OfIVec2(Math.round(environment.eyeBlockLightSmooth() * LIGHT_STEP),
			Math.round(environment.eyeSkyLightSmooth() * LIGHT_STEP)));
		uniforms.put("isEyeInWater", new OfInt(environment.eyeFluid()));

		uniforms.put("rainStrength", new OfFloat(environment.rain()));
		uniforms.put("thunderStrength", new OfFloat(environment.thunder()));
		uniforms.put("wetness", new OfFloat(environment.wetness()));
		uniforms.put("nightVision", new OfFloat(environment.nightVision()));
		uniforms.put("blindness", new OfFloat(environment.blindness()));
		uniforms.put("screenBrightness", new OfFloat(environment.screenBrightness()));
		uniforms.put("centerDepthSmooth", new OfFloat(environment.centerDepthSmooth()));
		uniforms.put("moonPhase", new OfInt(environment.moonPhase()));
		uniforms.put("eyeAltitude", new OfFloat((float) environment.cameraY()));
		uniforms.put("darknessFactor", new OfFloat(NO_DARKNESS));
		uniforms.put("darknessLightFactor", new OfFloat(NO_DARKNESS));

		float[] fog = environment.fogColor();
		uniforms.put("fogColor", new OfVec3(fog[0], fog[1], fog[2]));
		float[] sky = environment.skyColor();
		uniforms.put("skyColor", new OfVec3(sky[0], sky[1], sky[2]));
	}

	private static void putCelestial(Map<String, UniformValue> uniforms, Environment environment, PackConstants constants,
			float[] modelView, ShadowView mapView) {
		Celestial celestial = Celestial.of(environment.skyAngle(), constants.sunPathRotation(), modelView);
		uniforms.put("sunPosition", vec3(celestial.sunPosition()));
		uniforms.put("moonPosition", vec3(celestial.moonPosition()));
		uniforms.put("shadowLightPosition", vec3(celestial.shadowLightPosition()));
		uniforms.put("upPosition", vec3(celestial.upPosition()));
		uniforms.put("sunAngle", new OfFloat(celestial.sunAngle()));
		uniforms.put("shadowAngle", new OfFloat(celestial.shadowAngle()));

		// A map kept from an earlier frame is looked up through the camera it was drawn with, not this frame's.
		ShadowView shadow = mapView != null ? mapView : ShadowView.of(environment, constants);
		float[] shadowView = shadow.modelView();
		float[] shadowProjection = shadow.projection();
		uniforms.put("shadowModelView", new OfMat4(shadowView));
		uniforms.put("shadowModelViewInverse", new OfMat4(MatrixMath.invert(shadowView)));
		uniforms.put("shadowProjection", new OfMat4(shadowProjection));
		uniforms.put("shadowProjectionInverse", new OfMat4(MatrixMath.invert(shadowProjection)));
	}

	/** No entity is being drawn while the pack's passes run; a geometry program that draws one sets its own. */
	private static void putEntityDefaults(Map<String, UniformValue> uniforms) {
		uniforms.put("entityId", new OfInt(0));
		uniforms.put("blockEntityId", new OfInt(0));
		uniforms.put("entityColor", new OfVec4(0.0F, 0.0F, 0.0F, 0.0F));
	}

	private static OfVec3 vec3(float[] values) {
		return new OfVec3(values[0], values[1], values[2]);
	}
}
