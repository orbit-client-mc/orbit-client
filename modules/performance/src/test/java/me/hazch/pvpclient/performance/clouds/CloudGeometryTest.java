package me.hazch.pvpclient.performance.clouds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CloudGeometryTest {

	private static List<float[]> emit(boolean bottom, boolean top, float ox, float oy, float oz) {
		List<float[]> out = new ArrayList<>();
		CloudGeometry.emit((x, y, z, u, v, r, g, b, nx, ny, nz) -> out.add(new float[] {x, y, z, u, v, r, g, b, nx, ny, nz}),
			0.125F, 0.5F, bottom, top, 1.0F, 0.9F, 0.8F, ox, oy, oz);
		return out;
	}

	@Test
	void cachedGeometryPlusTranslationEqualsVanillaPerFrameGeometry() {
		float ab = 0.37F;
		float ac = 0.81F;
		float j = -2.4F;
		List<float[]> vanilla = emit(true, true, -ab, j, -ac);
		List<float[]> cached = emit(true, true, 0, 0, 0);

		assertThat(cached).hasSameSizeAs(vanilla);
		for (int i = 0; i < vanilla.size(); i++) {
			float[] expected = vanilla.get(i);
			float[] moved = cached.get(i).clone();
			moved[0] -= ab;
			moved[1] += j;
			moved[2] -= ac;
			assertThat(moved).as("vertex %d", i).containsExactly(expected, within(1e-4F));
		}
	}

	@Test
	void vertexCountMatchesVanillaLoops() {
		// 64 cells x (bottom 4 + top 4) + side faces: 5 columns per side condition, 8 cells deep, 8 quads each.
		int faces = 64 * 8;
		int sides = 4 * 5 * 8 * 8 * 4;

		assertThat(emit(true, true, 0, 0, 0)).hasSize(faces + sides);
		assertThat(emit(false, true, 0, 0, 0)).hasSize(64 * 4 + sides);
		assertThat(emit(false, false, 0, 0, 0)).hasSize(sides);
	}

	@Test
	void firstVertexIsVanillasFirstBottomCorner() {
		float[] first = emit(true, true, -0.25F, 3.0F, -0.5F).get(0);

		// ah = ai = -3: vertex(al + 0, j + 0, am + 8), texture(aj * y + z, (ak + 8) * y + aa), colour * 0.7, normal down.
		assertThat(first).containsExactly(new float[] {
			-24 - 0.25F, 3.0F, -24 - 0.5F + 8,
			-24 * 0.00390625F + 0.125F, (-24 + 8) * 0.00390625F + 0.5F,
			0.7F, 0.9F * 0.7F, 0.8F * 0.7F,
			0, -1, 0
		}, within(1e-6F));
	}
}
