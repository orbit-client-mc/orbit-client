package me.hazch.pvpclient.visual.crosshair;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class CrosshairShapeTest {

	@Test
	void crossHasFourArmsAroundTheGap() {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(CrosshairStyle.CROSS, 5, 1, 2);
		assertThat(rects).hasSize(4);
		// No arm touches the centre pixel: the gap is left empty.
		assertThat(rects).noneMatch(rect -> rect.x() <= 0 && rect.x() + rect.width() > 0
			&& rect.y() <= 0 && rect.y() + rect.height() > 0);
	}

	@Test
	void crossIsSymmetricInLength() {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(CrosshairStyle.CROSS, 6, 2, 3);
		assertThat(rects).allMatch(rect -> Math.max(rect.width(), rect.height()) == 6);
	}

	@Test
	void tShapeHasNoUpperArm() {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(CrosshairStyle.T_SHAPE, 5, 1, 2);
		assertThat(rects).hasSize(3);
		assertThat(rects).noneMatch(rect -> rect.y() + rect.height() <= 0 && rect.width() == 1);
	}

	@Test
	void crossWithDotAddsACentrePiece() {
		assertThat(CrosshairShape.rects(CrosshairStyle.CROSS_DOT, 5, 1, 2)).hasSize(5);
	}

	@Test
	void dotIsAtLeastTwoPixelsWide() {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(CrosshairStyle.DOT, 5, 1, 2);
		assertThat(rects).singleElement().satisfies(rect -> assertThat(rect.width()).isEqualTo(2));
	}

	@Test
	void outlineGrowsEveryRectangleByOnePixel() {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(CrosshairStyle.DOT, 5, 3, 0);
		CrosshairShape.Rect grown = CrosshairShape.outline(rects).get(0);
		assertThat(grown.width()).isEqualTo(rects.get(0).width() + 2);
		assertThat(grown.x()).isEqualTo(rects.get(0).x() - 1);
	}
}
