package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfIVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfMat4;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec3;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec4;
import org.junit.jupiter.api.Test;

/** The uniforms about the weather, the light, the sun and the shadow camera. */
class UniformsEnvironmentTest {

	private static final FrameClock CLOCK = new FrameClock(1.0F, 0.016F, 7);

	private static Environment environment(float skyAngle, int eyeFluid, float rain) {
		return new Environment(
			100.5, 64.0, -20.25, 100.0, 64.0, -20.0,
			skyAngle, 3,
			4, 15, 4.0F, 14.5F,
			eyeFluid,
			rain, 0.5F, 0.25F,
			0.75F, 0.1F, 0.5F,
			0.4F,
			0.8F, 0.4F, 1,
			new float[] {0.1F, 0.2F, 0.3F}, new float[] {0.4F, 0.5F, 0.6F});
	}

	private static FrameState frame(Environment environment, PackConstants constants) {
		float[] projection = MatrixMath.ortho(-1, 1, -1, 1, 0.05F, 256.0F);
		return new FrameState(1280, 720, projection, MatrixMath.identity(), projection, MatrixMath.identity(), CLOCK, 6000L,
			environment, constants);
	}

	private static Map<String, UniformValue> compute(Environment environment, PackConstants constants) {
		return Uniforms.compute(frame(environment, constants));
	}

	@Test
	void theCameraIsWhereItIsNowAndWhereItWasTheFrameBefore() {
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 0, 0.0F), PackConstants.defaults());

		assertThat(uniforms).containsEntry("cameraPosition", new OfVec3(100.5F, 64.0F, -20.25F))
			.containsEntry("previousCameraPosition", new OfVec3(100.0F, 64.0F, -20.0F));
	}

	@Test
	void theLightAtTheEyesIsReportedInSixteenthsOfTheMaximum() {
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 0, 0.0F), PackConstants.defaults());

		assertThat(uniforms).containsEntry("eyeBrightness", new OfIVec2(4 * 16, 15 * 16))
			.containsEntry("eyeBrightnessSmooth", new OfIVec2(4 * 16, 232));
	}

	@Test
	void weatherAndEffectsAreWhatTheGameSays() {
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 1, 0.9F), PackConstants.defaults());

		assertThat(uniforms).containsEntry("isEyeInWater", new OfInt(1)).containsEntry("rainStrength", new OfFloat(0.9F))
			.containsEntry("thunderStrength", new OfFloat(0.5F)).containsEntry("wetness", new OfFloat(0.25F))
			.containsEntry("nightVision", new OfFloat(0.75F)).containsEntry("blindness", new OfFloat(0.1F))
			.containsEntry("screenBrightness", new OfFloat(0.5F)).containsEntry("moonPhase", new OfInt(3))
			.containsEntry("centerDepthSmooth", new OfFloat(0.4F));
	}

	@Test
	void theAltitudeOfTheEyesAndTheAbsenceOfDarknessAreKnown() {
		Environment env = environment(0.0F, 0, 0.0F);
		Map<String, UniformValue> uniforms = compute(env, PackConstants.defaults());
		Map<String, Double> scalars = Uniforms.scalars(frame(env, PackConstants.defaults()));

		assertThat(uniforms).containsEntry("eyeAltitude", new OfFloat(64.0F)).containsEntry("darknessFactor", new OfFloat(0.0F))
			.containsEntry("darknessLightFactor", new OfFloat(0.0F));
		assertThat(scalars).containsEntry("eyeAltitude", 64.0).containsEntry("darknessFactor", 0.0);
	}

	@Test
	void whatFallsInTheBiomeDependsOnItsRainfallAndTemperature() {
		assertThat(Uniforms.precipitation(withBiome(0.8F, 0.4F))).isEqualTo(1);
		assertThat(Uniforms.precipitation(withBiome(0.0F, 0.5F))).isEqualTo(2);
		assertThat(Uniforms.precipitation(withBiome(2.0F, 0.0F))).isZero();
		assertThat(Uniforms.scalars(frame(withBiome(0.8F, 0.4F), PackConstants.defaults()))).containsEntry("biome_precipitation", 1.0);
	}

	private static Environment withBiome(float temperature, float rainfall) {
		Environment base = environment(0.0F, 0, 0.0F);
		return new Environment(base.cameraX(), base.cameraY(), base.cameraZ(), base.previousCameraX(), base.previousCameraY(),
			base.previousCameraZ(), base.skyAngle(), base.moonPhase(), base.eyeBlockLight(), base.eyeSkyLight(), base.eyeBlockLightSmooth(),
			base.eyeSkyLightSmooth(), base.eyeFluid(), base.rain(), base.thunder(), base.wetness(), base.nightVision(), base.blindness(),
			base.screenBrightness(), base.centerDepthSmooth(), temperature, rainfall, base.biome(), base.fogColor(), base.skyColor());
	}

	@Test
	void theFogAndTheSkyHaveTheirColours() {
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 0, 0.0F), PackConstants.defaults());

		assertThat(uniforms).containsEntry("fogColor", new OfVec3(0.1F, 0.2F, 0.3F)).containsEntry("skyColor", new OfVec3(0.4F, 0.5F, 0.6F));
	}

	@Test
	void theSunAndTheMoonFollowTheTimeOfDayAndThePacksTilt() {
		PackConstants tilted = PackConstants.parse(List.of("const float sunPathRotation = 0.0;\n"));
		Map<String, UniformValue> noon = compute(environment(0.0F, 0, 0.0F), tilted);
		Map<String, UniformValue> midnight = compute(environment(0.5F, 0, 0.0F), tilted);

		OfVec3 noonSun = (OfVec3) noon.get("sunPosition");
		assertThat(noonSun.y()).isCloseTo(100.0F, within(0.01F));
		assertThat(noon.get("shadowLightPosition")).isEqualTo(noon.get("sunPosition"));
		assertThat(midnight.get("shadowLightPosition")).isEqualTo(midnight.get("moonPosition"));
		assertThat(((OfVec3) midnight.get("moonPosition")).y()).isCloseTo(100.0F, within(0.01F));
		assertThat(((OfFloat) noon.get("sunAngle")).value()).isCloseTo(0.25F, within(0.0001F));
		assertThat(((OfVec3) noon.get("upPosition")).y()).isCloseTo(100.0F, within(0.01F));
	}

	@Test
	void theShadowCameraIsAnOrthographicBoxAsBigAsTheShadowDistance() {
		PackConstants constants = PackConstants.parse(List.of("const float shadowDistance = 110.0;\n"));
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 0, 0.0F), constants);

		float[] projection = ((OfMat4) uniforms.get("shadowProjection")).values();
		assertThat(projection[0]).isCloseTo(1.0F / 110.0F, within(0.00001F));
		float[] product = MatrixMath.multiply(((OfMat4) uniforms.get("shadowProjection")).values(),
			((OfMat4) uniforms.get("shadowProjectionInverse")).values());
		assertThat(product).containsExactly(MatrixMath.identity(), within(0.0005F));
		float[] viewProduct = MatrixMath.multiply(((OfMat4) uniforms.get("shadowModelView")).values(),
			((OfMat4) uniforms.get("shadowModelViewInverse")).values());
		assertThat(viewProduct).containsExactly(MatrixMath.identity(), within(0.0005F));
	}

	@Test
	void nothingCameToTheProgramsAsNotANumber() {
		Map<String, UniformValue> uniforms = Uniforms.compute(new FrameState(
			1, 1, MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(), FrameClock.START, 0L));

		for (Map.Entry<String, UniformValue> entry : uniforms.entrySet()) {
			for (float value : floatsOf(entry.getValue())) {
				assertThat(value).as(entry.getKey()).isFinite();
			}
		}
		assertThat(((OfVec3) uniforms.get("sunPosition")).y()).isCloseTo(100.0F, within(0.01F));
	}

	@Test
	void theEntityUniformsAreZeroWhenNoEntityIsBeingDrawn() {
		Map<String, UniformValue> uniforms = compute(environment(0.0F, 0, 0.0F), PackConstants.defaults());

		assertThat(uniforms).containsEntry("entityId", new OfInt(0)).containsEntry("blockEntityId", new OfInt(0))
			.containsEntry("entityColor", new OfVec4(0.0F, 0.0F, 0.0F, 0.0F));
	}

	private static float[] floatsOf(UniformValue value) {
		return switch (value) {
			case OfInt i -> new float[] {i.value()};
			case OfFloat f -> new float[] {f.value()};
			case OfIVec2 v -> new float[] {v.x(), v.y()};
			case UniformValue.OfVec2 v -> new float[] {v.x(), v.y()};
			case OfVec3 v -> new float[] {v.x(), v.y(), v.z()};
			case OfVec4 v -> new float[] {v.x(), v.y(), v.z(), v.w()};
			case OfMat4 m -> m.values();
		};
	}
}
