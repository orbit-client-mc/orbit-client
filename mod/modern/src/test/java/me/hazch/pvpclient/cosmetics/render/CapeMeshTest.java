package me.hazch.pvpclient.cosmetics.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class CapeMeshTest {

	@Test
	void everyFaceLooksOutOfTheBoxAlongOneAxis() {
		// Rounded: a product with zero may come out as -0, which a vector does not count as equal to 0.
		List<List<Integer>> normals = CapeMesh.faces().stream().map(CapeMesh.Face::normal).map(CapeMeshTest::rounded)
			.toList();

		// Right and left edges, top and bottom ends, the side seen from behind (z = -1) and the inner one.
		assertThat(normals).containsExactly(List.of(1, 0, 0), List.of(-1, 0, 0), List.of(0, -1, 0), List.of(0, 1, 0),
			List.of(0, 0, -1), List.of(0, 0, 1));
	}

	private static List<Integer> rounded(Vector3f normal) {
		return List.of(Math.round(normal.x()), Math.round(normal.y()), Math.round(normal.z()));
	}

	@Test
	void eachFaceIsAQuad() {
		assertThat(CapeMesh.faces()).allSatisfy(face -> assertThat(face.corners()).hasSize(4));
	}
}
