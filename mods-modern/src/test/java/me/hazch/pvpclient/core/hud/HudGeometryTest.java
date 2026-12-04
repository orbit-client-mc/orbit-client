package me.hazch.pvpclient.core.hud;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class HudGeometryTest {

	private static final int SCREEN_WIDTH = 480;
	private static final int SCREEN_HEIGHT = 270;

	@Test
	void topLeftOffsetIsMeasuredFromTheCorner() {
		HudGeometry.Box box = HudGeometry.resolve(HudPlacement.at(HudAnchor.TOP_LEFT, 4, 6), 40, 10, SCREEN_WIDTH, SCREEN_HEIGHT);

		assertThat(box).isEqualTo(new HudGeometry.Box(4, 6, 40, 10));
	}

	@Test
	void rightAndBottomAnchorsKeepTheElementAgainstThatEdge() {
		HudGeometry.Box box = HudGeometry.resolve(HudPlacement.at(HudAnchor.BOTTOM_RIGHT, -4, -4), 40, 10, SCREEN_WIDTH,
			SCREEN_HEIGHT);

		assertThat(box.x() + box.width()).isEqualTo(SCREEN_WIDTH - 4);
		assertThat(box.y() + box.height()).isEqualTo(SCREEN_HEIGHT - 4);
	}

	@Test
	void centreAnchorCentresTheScaledElement() {
		HudPlacement placement = HudPlacement.at(HudAnchor.CENTER, 0, 0).withScale(2.0F);

		HudGeometry.Box box = HudGeometry.resolve(placement, 40, 10, SCREEN_WIDTH, SCREEN_HEIGHT);

		assertThat(box).isEqualTo(new HudGeometry.Box(200, 125, 80, 20));
	}

	@Test
	void keepsTheElementOnScreenWhenTheWindowShrinks() {
		HudGeometry.Box box = HudGeometry.resolve(HudPlacement.at(HudAnchor.TOP_LEFT, 900, 500), 40, 10, SCREEN_WIDTH,
			SCREEN_HEIGHT);

		assertThat(box.x()).isEqualTo(SCREEN_WIDTH - 40);
		assertThat(box.y()).isEqualTo(SCREEN_HEIGHT - 10);
	}

	@Test
	void movingAnchorsToTheThirdTheCentreFallsIn() {
		HudPlacement start = HudPlacement.at(HudAnchor.TOP_LEFT, 4, 4);

		HudPlacement moved = HudGeometry.moveTo(start, 430, 250, 40, 10, SCREEN_WIDTH, SCREEN_HEIGHT);

		assertThat(moved.anchor()).isEqualTo(HudAnchor.BOTTOM_RIGHT);
		assertThat(HudGeometry.resolve(moved, 40, 10, SCREEN_WIDTH, SCREEN_HEIGHT))
			.isEqualTo(new HudGeometry.Box(430, 250, 40, 10));
	}

	@Test
	void moveThenResolveRoundTripsForEveryRegion() {
		for (int x = 0; x <= SCREEN_WIDTH - 40; x += 37) {
			for (int y = 0; y <= SCREEN_HEIGHT - 10; y += 23) {
				HudPlacement moved = HudGeometry.moveTo(HudPlacement.at(HudAnchor.CENTER, 0, 0), x, y, 40, 10,
					SCREEN_WIDTH, SCREEN_HEIGHT);
				HudGeometry.Box box = HudGeometry.resolve(moved, 40, 10, SCREEN_WIDTH, SCREEN_HEIGHT);
				assertThat(box.x()).isEqualTo(x);
				assertThat(box.y()).isEqualTo(y);
			}
		}
	}

	@Test
	void movingClampsToTheScreen() {
		HudPlacement moved = HudGeometry.moveTo(HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0), -50, -50, 40, 10, SCREEN_WIDTH,
			SCREEN_HEIGHT);

		assertThat(moved).isEqualTo(HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0));
	}

	@Test
	void nearestAnchorSplitsTheScreenInThirds() {
		assertThat(HudAnchor.nearest(10, 10, 300, 300)).isEqualTo(HudAnchor.TOP_LEFT);
		assertThat(HudAnchor.nearest(150, 150, 300, 300)).isEqualTo(HudAnchor.CENTER);
		assertThat(HudAnchor.nearest(299, 150, 300, 300)).isEqualTo(HudAnchor.MIDDLE_RIGHT);
		assertThat(HudAnchor.nearest(400, 400, 300, 300)).isEqualTo(HudAnchor.BOTTOM_RIGHT);
	}

	@Test
	void placementClampsScaleAndOffsetsAndRejectsNan() {
		HudPlacement placement = new HudPlacement(true, HudAnchor.TOP_LEFT, 99_999, -99_999, 10.0F);

		assertThat(placement.scale()).isEqualTo(HudPlacement.MAX_SCALE);
		assertThat(placement.x()).isEqualTo(HudPlacement.MAX_OFFSET);
		assertThat(placement.y()).isEqualTo(-HudPlacement.MAX_OFFSET);
		assertThat(placement.withScale(0.1F).scale()).isEqualTo(HudPlacement.MIN_SCALE);
		assertThatIllegalArgumentException().isThrownBy(() -> placement.withScale(Float.NaN));
	}
}
