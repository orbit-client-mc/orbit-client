package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.core.hud.HudPlacement;
import org.junit.jupiter.api.Test;

/** Resizing by a corner: a 100 x 40 element at (200, 100), on a 960 x 540 screen. */
class HudResizeTest {

	private static final HudGeometry.Box BOX = new HudGeometry.Box(200, 100, 100, 40);
	private static final int SCREEN_WIDTH = 960;
	private static final int SCREEN_HEIGHT = 540;

	private static HudResize.Result drag(HudResize.Corner corner, float x, float y) {
		return HudResize.of(corner, BOX, 100, 40, x, y, SCREEN_WIDTH, SCREEN_HEIGHT);
	}

	@Test
	void draggingTheBottomRightCornerOutwardsGrowsAndKeepsTheTopLeftStill() {
		HudResize.Result result = drag(HudResize.Corner.BOTTOM_RIGHT, 400, 180);

		assertThat(result.scale()).isEqualTo(2.0F);
		assertThat(result.left()).isEqualTo(200);
		assertThat(result.top()).isEqualTo(100);
	}

	@Test
	void draggingTheTopLeftCornerKeepsTheBottomRightStill() {
		HudResize.Result result = drag(HudResize.Corner.TOP_LEFT, 150, 80);

		assertThat(result.scale()).isEqualTo(1.5F);
		assertThat(result.left() + 100 * result.scale()).isEqualTo(300);
		assertThat(result.top() + 40 * result.scale()).isEqualTo(140);
	}

	@Test
	void theOtherCornersKeepTheirOppositeStill() {
		HudResize.Result topRight = drag(HudResize.Corner.TOP_RIGHT, 400, 60);
		HudResize.Result bottomLeft = drag(HudResize.Corner.BOTTOM_LEFT, 100, 180);

		assertThat(topRight.scale()).isEqualTo(2.0F);
		assertThat(topRight.left()).isEqualTo(200);
		assertThat(topRight.top()).isEqualTo(60);
		assertThat(bottomLeft.scale()).isEqualTo(2.0F);
		assertThat(bottomLeft.left()).isEqualTo(100);
		assertThat(bottomLeft.top()).isEqualTo(100);
	}

	@Test
	void movingAlongOneAxisOnlyStillResizesInProportion() {
		HudResize.Result result = drag(HudResize.Corner.BOTTOM_RIGHT, 358, 140);

		assertThat(result.scale()).isCloseTo(1.5F, within(0.01F));
	}

	@Test
	void theSizeStaysWithinItsLimits() {
		assertThat(drag(HudResize.Corner.BOTTOM_RIGHT, 0, 0).scale()).isEqualTo(HudPlacement.MIN_SCALE);
		assertThat(drag(HudResize.Corner.BOTTOM_RIGHT, 5000, 5000).scale()).isEqualTo(HudPlacement.MAX_SCALE);
	}

	@Test
	void itNeverGrowsPastTheEdgeOfTheScreenWhichWouldMoveTheStillCorner() {
		HudGeometry.Box nearRight = new HudGeometry.Box(810, 100, 100, 40);

		HudResize.Result result = HudResize.of(HudResize.Corner.BOTTOM_RIGHT, nearRight, 100, 40, 1400, 400,
			SCREEN_WIDTH, SCREEN_HEIGHT);

		assertThat(result.scale()).isEqualTo(1.5F);
		assertThat(result.left()).isEqualTo(810);
	}

	@Test
	void theCornerUnderThePointerIsFoundWithinReach() {
		assertThat(HudResize.cornerAt(10, 20, 100, 40, 108, 62, 12)).contains(HudResize.Corner.BOTTOM_RIGHT);
		assertThat(HudResize.cornerAt(10, 20, 100, 40, 4, 16, 12)).contains(HudResize.Corner.TOP_LEFT);
		assertThat(HudResize.cornerAt(10, 20, 100, 40, 60, 40, 12)).isEmpty();
	}

	@Test
	void aSmallBoxKeepsItsMiddleForMovingIt() {
		assertThat(HudResize.cornerAt(0, 0, 20, 12, 10, 6, 12)).isEmpty();
		assertThat(HudResize.cornerAt(0, 0, 20, 12, -3, -3, 12)).contains(HudResize.Corner.TOP_LEFT);
	}
}
