package me.hazch.pvpclient.cosmetics.cape;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class CapeFramingTest {

	/** 1600 by 800: filling the cape takes a 500 by 800 piece. */
	private static final int WIDTH = 1600;
	private static final int HEIGHT = 800;

	@Test
	void movingToAnEndShowsThatEndOfTheImage() {
		assertThat(fit(new CapeFraming(100, 0, 50, 0)).cropX()).isZero();
		assertThat(fit(new CapeFraming(100, 100, 50, 0)).cropX()).isEqualTo(1100);
	}

	@Test
	void zoomingInUsesASmallerPiece() {
		CapeFit fit = fit(new CapeFraming(200, 50, 50, 0));

		assertThat(fit.cropWidth()).isEqualTo(250);
		assertThat(fit.cropHeight()).isEqualTo(400);
		assertThat(fit.cropX()).isEqualTo(675);
		assertThat(fit.cropY()).isEqualTo(200);
		assertThat(fit.width()).isEqualTo(250);
		assertThat(fit.coversTheCape()).isTrue();
	}

	@Test
	void zoomingOutUsesTheWholeImageAndLeavesRoomAroundIt() {
		int whole = CapeFraming.wholeZoom(WIDTH, HEIGHT);

		CapeFit fit = fit(new CapeFraming(whole, 50, 50, 0));

		assertThat(fit.cropX()).isZero();
		assertThat(fit.cropY()).isZero();
		assertThat(fit.cropWidth()).isEqualTo(WIDTH);
		assertThat(fit.cropHeight()).isEqualTo(HEIGHT);
		assertThat(fit.coversTheCape()).isFalse();
		// As wide as the cape, and as tall as its shape asks, with the rest above and below.
		assertThat(fit.targetWidth()).isCloseTo(fit.width(), within(8));
		assertThat((double) fit.targetHeight() / fit.targetWidth()).isCloseTo(0.5, within(0.02));
		assertThat(fit.targetY()).isCloseTo((fit.height() - fit.targetHeight()) / 2, within(1));
	}

	@Test
	void theWholeImageFitsAtTheZoomGivenForIt() {
		for (int[] size : new int[][] {{1600, 800}, {500, 2000}, {640, 1024}, {333, 100}, {100, 333}}) {
			CapeView view = CapeView.of(size[0], size[1], new CapeFraming(
				CapeFraming.wholeZoom(size[0], size[1]), 50, 50, 0));

			assertThat(view.width()).isGreaterThanOrEqualTo(size[0] - 0.001);
			assertThat(view.height()).isGreaterThanOrEqualTo(size[1] - 0.001);
		}
	}

	@Test
	void aTargetNeverLeavesTheFace() {
		for (int zoom : new int[] {10, 33, 100, 450, 800}) {
			for (int position : new int[] {0, 37, 100}) {
				CapeFit fit = CapeFit.of(1921, 1079, 37, new CapeFraming(zoom, position, 100 - position, 0));

				assertThat(fit.targetX()).isNotNegative();
				assertThat(fit.targetY()).isNotNegative();
				assertThat(fit.targetWidth()).isBetween(1, fit.width() - fit.targetX());
				assertThat(fit.targetHeight()).isBetween(1, fit.height() - fit.targetY());
				assertThat(fit.cropX() + fit.cropWidth()).isLessThanOrEqualTo(1921);
				assertThat(fit.cropY() + fit.cropHeight()).isLessThanOrEqualTo(1079);
				assertThat((long) fit.width() * fit.height() * 37).isLessThanOrEqualTo(CapeFit.ANIMATION_PIXELS);
			}
		}
	}

	@Test
	void draggingMovesTheImageWithThePointer() {
		CapeFraming start = CapeFraming.CENTERED;

		// A tenth of the preview to the right: the image follows, so a part further left comes into view.
		CapeFraming dragged = start.dragged(0.1, 0, WIDTH, HEIGHT);

		CapeView before = CapeView.of(WIDTH, HEIGHT, start);
		CapeView after = CapeView.of(WIDTH, HEIGHT, dragged);
		assertThat(before.x() - after.x()).isCloseTo(before.width() / 10, within(6.0));
		assertThat(dragged.yPercent()).isEqualTo(50);
	}

	@Test
	void draggingStopsAtTheEndsAndIgnoresADirectionWithNoRoom() {
		assertThat(CapeFraming.CENTERED.dragged(50, 50, WIDTH, HEIGHT).xPercent()).isZero();
		assertThat(CapeFraming.CENTERED.dragged(-50, 0, WIDTH, HEIGHT).xPercent()).isEqualTo(100);
		// The whole height is already in view, so there is nowhere to move up or down.
		assertThat(CapeFraming.CENTERED.dragged(0, 0.5, WIDTH, HEIGHT).yPercent()).isEqualTo(50);
	}

	@Test
	void draggingAZoomedOutImageAlsoFollowsThePointer() {
		CapeFraming small = new CapeFraming(CapeFraming.wholeZoom(WIDTH, HEIGHT), 50, 50, 0);

		CapeFraming dragged = small.dragged(0, 0.1, WIDTH, HEIGHT);

		// Further down on the cape: the view starts higher above the image.
		assertThat(CapeView.of(WIDTH, HEIGHT, dragged).y()).isLessThan(CapeView.of(WIDTH, HEIGHT, small).y());
	}

	@Test
	void zoomStaysWithinItsRange() {
		assertThat(CapeFraming.CENTERED.zoomedBy(1000).zoomPercent()).isEqualTo(CapeFraming.MAX_ZOOM);
		assertThat(CapeFraming.CENTERED.zoomedBy(-1000).zoomPercent()).isEqualTo(CapeFraming.MIN_ZOOM);
		assertThat(CapeFraming.CENTERED.zoomedBy(1).zoomPercent()).isEqualTo(110);
		assertThat(CapeFraming.CENTERED.zoomedBy(1).zoomedBy(-1).zoomPercent()).isEqualTo(100);
		// Even where a tenth is less than one.
		assertThat(new CapeFraming(CapeFraming.MIN_ZOOM, 50, 50, 0).zoomedBy(1).zoomPercent())
			.isGreaterThan(CapeFraming.MIN_ZOOM);
	}

	@Test
	void valuesOutsideTheRangesAreRefused() {
		assertThatThrownBy(() -> new CapeFraming(9, 50, 50, 0)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CapeFraming(100, 101, 50, 0)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CapeFraming(100, 50, -1, 0)).isInstanceOf(IllegalArgumentException.class);
	}

	private static CapeFit fit(CapeFraming framing) {
		return CapeFit.of(WIDTH, HEIGHT, 1, framing);
	}
}
