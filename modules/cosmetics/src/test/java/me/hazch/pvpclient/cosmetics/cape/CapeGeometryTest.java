package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import me.hazch.pvpclient.cosmetics.cape.CapeGeometry.Corner;
import org.junit.jupiter.api.Test;

/**
 * The game's cape box goes from x -5 to 5, y 0 (shoulders) to 16 and z -1 to 0, and is turned half a turn when
 * drawn: the side at z -1 is the one seen from behind, where the game puts x -5 on the left of its texture.
 */
class CapeGeometryTest {

	private static final float TOLERANCE = 0.0001F;

	@Test
	void theSideSeenFromBehindShowsTheWholePictureUpright() {
		List<Corner> outer = faceWhere(corner -> corner.z() == -1);

		assertUv(outer, -5, 0, 0, 0);
		assertUv(outer, 5, 0, 1, 0);
		assertUv(outer, -5, 16, 0, 1);
		assertUv(outer, 5, 16, 1, 1);
	}

	@Test
	void theSideAgainstTheBackIsNotMirroredForWhoeverSeesIt() {
		List<Corner> inner = faceWhere(corner -> corner.z() == 0);

		assertUv(inner, 5, 0, 0, 0);
		assertUv(inner, -5, 0, 1, 0);
		assertUv(inner, 5, 16, 0, 1);
	}

	@Test
	void everyEdgeContinuesFromThePictureOnTheOutside() {
		for (List<Corner> face : CapeGeometry.faces()) {
			for (Corner corner : face) {
				if (corner.z() == -1 && face.stream().anyMatch(other -> other.z() == 0)) {
					assertThat(corner.u()).isCloseTo((corner.x() + 5) / 10, within(TOLERANCE));
					assertThat(corner.v()).isCloseTo(corner.y() / 16, within(TOLERANCE));
				}
			}
		}
	}

	@Test
	void anEdgeUsesTheStripOfThePictureAlongIt() {
		List<Corner> left = faceWhere(corner -> corner.x() == -5);
		List<Corner> top = faceWhere(corner -> corner.y() == 0);

		assertThat(left).extracting(Corner::u).allSatisfy(u -> assertThat(u).isBetween(0F, 0.1F));
		assertThat(top).extracting(Corner::v).allSatisfy(v -> assertThat(v).isBetween(0F, 0.0625F));
	}

	@Test
	void theBoxIsClosed() {
		assertThat(CapeGeometry.faces()).hasSize(6).allSatisfy(face -> assertThat(face).hasSize(4));
	}

	private static List<Corner> faceWhere(java.util.function.Predicate<Corner> onIt) {
		return CapeGeometry.faces().stream().filter(face -> face.stream().allMatch(onIt)).findFirst().orElseThrow();
	}

	private static void assertUv(List<Corner> face, float x, float y, float u, float v) {
		Corner corner = face.stream().filter(c -> c.x() == x && c.y() == y).findFirst().orElseThrow();
		assertThat(corner.u()).isCloseTo(u, within(TOLERANCE));
		assertThat(corner.v()).isCloseTo(v, within(TOLERANCE));
	}
}
