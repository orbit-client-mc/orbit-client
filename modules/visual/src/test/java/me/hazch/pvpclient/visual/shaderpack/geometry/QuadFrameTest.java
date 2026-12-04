package me.hazch.pvpclient.visual.shaderpack.geometry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class QuadFrameTest {

	private static final float EPS = 1e-5f;

	/** A unit quad on the plane z = 1 facing +z, counter-clockwise as seen from +z; u grows with x, v grows downwards. */
	private static QuadFrame frontFace() {
		return QuadFrame.of(
			new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new float[] {1, 1, 1, 1},
			new float[] {0, 1, 1, 0}, new float[] {1, 1, 0, 0});
	}

	@Test
	void normalOfAFrontFacingQuadPointsTowardsTheViewer() {
		QuadFrame frame = frontFace();
		assertThat(frame.nx()).isCloseTo(0f, within(EPS));
		assertThat(frame.ny()).isCloseTo(0f, within(EPS));
		assertThat(frame.nz()).isCloseTo(1f, within(EPS));
	}

	@Test
	void normalOfATopFaceIsUp() {
		// y = 1, counter-clockwise seen from above: (0,0) (0,1) (1,1) (1,0) in x/z.
		QuadFrame top = QuadFrame.of(
			new float[] {0, 0, 1, 1}, new float[] {1, 1, 1, 1}, new float[] {0, 1, 1, 0},
			new float[] {0, 0, 1, 1}, new float[] {0, 1, 1, 0});
		assertThat(top.ny()).isCloseTo(1f, within(EPS));
		assertThat(top.nx()).isCloseTo(0f, within(EPS));
		assertThat(top.nz()).isCloseTo(0f, within(EPS));
	}

	@Test
	void reversingTheWindingFlipsTheNormal() {
		QuadFrame back = QuadFrame.of(
			new float[] {0, 0, 1, 1}, new float[] {0, 1, 1, 0}, new float[] {1, 1, 1, 1},
			new float[] {0, 0, 1, 1}, new float[] {1, 0, 0, 1});
		assertThat(back.nz()).isCloseTo(-1f, within(EPS));
	}

	@Test
	void normalIsUnitLengthForAQuadOfAnySize() {
		QuadFrame big = QuadFrame.of(
			new float[] {0, 16, 16, 0}, new float[] {0, 0, 16, 16}, new float[] {5, 5, 5, 5},
			new float[] {0, 1, 1, 0}, new float[] {1, 1, 0, 0});
		double length = Math.sqrt(big.nx() * big.nx() + big.ny() * big.ny() + big.nz() * big.nz());
		assertThat(length).isCloseTo(1.0, within(1e-6));
	}

	@Test
	void tangentFollowsTheDirectionInWhichUGrows() {
		QuadFrame frame = frontFace();
		assertThat(frame.tx()).isCloseTo(1f, within(EPS));
		assertThat(frame.ty()).isCloseTo(0f, within(EPS));
		assertThat(frame.tz()).isCloseTo(0f, within(EPS));
	}

	@Test
	void tangentIsPerpendicularToTheNormal() {
		QuadFrame slanted = QuadFrame.of(
			new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new float[] {0, 0, 1, 1},
			new float[] {0, 1, 1, 0}, new float[] {1, 1, 0, 0});
		float dot = slanted.nx() * slanted.tx() + slanted.ny() * slanted.ty() + slanted.nz() * slanted.tz();
		assertThat(dot).isCloseTo(0f, within(1e-4f));
	}

	@Test
	void handednessIsPlusOrMinusOneAndFlipsWithMirroredUv() {
		QuadFrame normal = frontFace();
		QuadFrame mirrored = QuadFrame.of(
			new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new float[] {1, 1, 1, 1},
			new float[] {1, 0, 0, 1}, new float[] {1, 1, 0, 0});
		assertThat(Math.abs(normal.handedness())).isEqualTo(1f);
		assertThat(mirrored.handedness()).isEqualTo(-normal.handedness());
	}

	@Test
	void midTexCoordIsTheCentreOfTheFourCoordinates() {
		QuadFrame frame = QuadFrame.of(
			new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new float[] {1, 1, 1, 1},
			new float[] {0.25f, 0.5f, 0.5f, 0.25f}, new float[] {0.75f, 0.75f, 0.5f, 0.5f});
		assertThat(frame.midU()).isCloseTo(0.375f, within(EPS));
		assertThat(frame.midV()).isCloseTo(0.625f, within(EPS));
	}

	@Test
	void aQuadWithNoAreaFallsBackToUpInsteadOfNaN() {
		QuadFrame flat = QuadFrame.of(
			new float[] {1, 1, 1, 1}, new float[] {2, 2, 2, 2}, new float[] {3, 3, 3, 3},
			new float[] {0, 1, 1, 0}, new float[] {1, 1, 0, 0});
		assertThat(flat.nx()).isEqualTo(0f);
		assertThat(flat.ny()).isEqualTo(1f);
		assertThat(flat.nz()).isEqualTo(0f);
		assertThat(Float.isNaN(flat.tx() + flat.ty() + flat.tz())).isFalse();
	}

	@Test
	void aQuadWithNoTextureAreaStillGivesAUsableTangent() {
		QuadFrame noUv = QuadFrame.of(
			new float[] {0, 1, 1, 0}, new float[] {0, 0, 1, 1}, new float[] {1, 1, 1, 1},
			new float[] {0.5f, 0.5f, 0.5f, 0.5f}, new float[] {0.5f, 0.5f, 0.5f, 0.5f});
		double length = Math.sqrt(noUv.tx() * noUv.tx() + noUv.ty() * noUv.ty() + noUv.tz() * noUv.tz());
		assertThat(length).isCloseTo(1.0, within(1e-5));
		float dot = noUv.nx() * noUv.tx() + noUv.ny() * noUv.ty() + noUv.nz() * noUv.tz();
		assertThat(dot).isCloseTo(0f, within(1e-4f));
	}

	@Test
	void nonFiniteInputsDoNotProduceNaN() {
		QuadFrame bad = QuadFrame.of(
			new float[] {Float.NaN, 1, 1, 0}, new float[] {0, 0, Float.POSITIVE_INFINITY, 1}, new float[] {1, 1, 1, 1},
			new float[] {0, 1, 1, 0}, new float[] {1, 1, 0, 0});
		assertThat(Float.isFinite(bad.nx() + bad.ny() + bad.nz())).isTrue();
		assertThat(Float.isFinite(bad.tx() + bad.ty() + bad.tz())).isTrue();
		assertThat(Float.isFinite(bad.midU() + bad.midV())).isTrue();
	}

	@Test
	void signedByteEncodingRoundTripsWithinOneStep() {
		int packed = QuadFrame.packSigned(0.5f, -1f, 0f, 1f);
		assertThat((byte) (packed & 0xFF)).isEqualTo((byte) 64);
		assertThat((byte) ((packed >> 8) & 0xFF)).isEqualTo((byte) -127);
		assertThat((byte) ((packed >> 16) & 0xFF)).isEqualTo((byte) 0);
		assertThat((byte) ((packed >>> 24) & 0xFF)).isEqualTo((byte) 127);
	}

	@Test
	void signedByteEncodingClampsOutOfRangeValues() {
		int packed = QuadFrame.packSigned(5f, -5f, Float.NaN, 0f);
		assertThat((byte) (packed & 0xFF)).isEqualTo((byte) 127);
		assertThat((byte) ((packed >> 8) & 0xFF)).isEqualTo((byte) -127);
		assertThat((byte) ((packed >> 16) & 0xFF)).isEqualTo((byte) 0);
	}
}
