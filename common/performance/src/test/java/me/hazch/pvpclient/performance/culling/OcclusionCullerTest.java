package me.hazch.pvpclient.performance.culling;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class OcclusionCullerTest {

	/** A world of air with the given opaque blocks. */
	private static final class Blocks implements OcclusionCuller.Opacity {
		private final Set<Long> opaque = new HashSet<>();
		private int lookups;

		Blocks wallX(int x, int fromY, int toY, int fromZ, int toZ) {
			for (int y = fromY; y <= toY; y++) {
				for (int z = fromZ; z <= toZ; z++) {
					opaque.add(key(x, y, z));
				}
			}
			return this;
		}

		@Override
		public boolean isOpaque(int x, int y, int z) {
			lookups++;
			return opaque.contains(key(x, y, z));
		}

		private static long key(int x, int y, int z) {
			return ((long) x & 0x1FFFFF) << 42 | ((long) y & 0x1FFFFF) << 21 | ((long) z & 0x1FFFFF);
		}
	}

	/** A player-sized box (0.6 x 1.8) standing at x, y, z. */
	private static boolean playerVisible(Blocks world, double eyeX, double eyeY, double eyeZ, double x, double y, double z) {
		return OcclusionCuller.isVisible(world, eyeX, eyeY, eyeZ, x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
	}

	@Test
	void entityInOpenAirIsVisible() {
		assertThat(playerVisible(new Blocks(), 0.5, 65.6, 0.5, 10.5, 64, 0.5)).isTrue();
	}

	@Test
	void entityBehindSolidWallIsHidden() {
		Blocks world = new Blocks().wallX(5, 60, 70, -5, 5);

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 10.5, 64, 0.5)).isFalse();
	}

	@Test
	void entityPeekingPastTheEdgeOfAWallIsVisible() {
		// Wall blocks z < 1. Seen from z = 0.5, the sight line past its edge (x = 5, z = 1) reaches z ~1.6 at
		// x = 10.25, so a box spanning z 1.3..1.9 sticks out with its far side and one at 0.4..1.0 does not.
		Blocks world = new Blocks().wallX(5, 60, 70, -5, 0);

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 10.5, 64, 1.6)).isTrue();
		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 10.5, 64, 0.7)).isFalse();
	}

	@Test
	void headAboveALowWallIsVisible() {
		// Wall up to y = 64 hides the legs (y 64..65) but not the head (up to 65.8).
		Blocks world = new Blocks().wallX(5, 60, 64, -5, 5);

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 10.5, 64, 0.5)).isTrue();
	}

	@Test
	void entityVisibleThroughAOneBlockHoleIsVisible() {
		Blocks world = new Blocks().wallX(5, 60, 70, -5, 5);
		world.opaque.remove(Blocks.key(5, 65, 0));

		assertThat(playerVisible(world, 0.5, 65.5, 0.5, 10.5, 64.6, 0.5)).isTrue();
	}

	@Test
	void cameraInsideAnOpaqueBlockSeesEverything() {
		Blocks world = new Blocks().wallX(0, 60, 70, -5, 5).wallX(5, 60, 70, -5, 5);

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 10.5, 64, 0.5)).isTrue();
	}

	@Test
	void entityRightNextToTheCameraIsNeverCulled() {
		Blocks world = new Blocks();

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 1.5, 64, 0.5)).isTrue();
		assertThat(world.lookups).isZero();
	}

	@Test
	void entityBeyondTheMaxDistanceIsNotTested() {
		Blocks world = new Blocks().wallX(5, 60, 70, -5, 5);

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 500.5, 64, 0.5)).isTrue();
		assertThat(world.lookups).isZero();
	}

	@Test
	void worksWithNegativeCoordinates() {
		Blocks world = new Blocks().wallX(-6, 60, 70, -15, -5);

		assertThat(playerVisible(world, -0.5, 65.6, -10.5, -12.5, 64, -10.5)).isFalse();
		assertThat(playerVisible(new Blocks(), -0.5, 65.6, -10.5, -12.5, 64, -10.5)).isTrue();
	}

	@Test
	void rayToAVisiblePointStopsAtTheFirstTarget() {
		Blocks world = new Blocks();

		assertThat(playerVisible(world, 0.5, 65.6, 0.5, 20.5, 64, 0.5)).isTrue();
		// One ray (the centre) of ~20 voxel steps, not nine.
		assertThat(world.lookups).isLessThan(30);
	}
}
