package me.hazch.pvpclient.visual.crosshair;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CrosshairShapeCacheTest {

	@Test
	void sameSettingsReturnTheSameShapeWithoutRebuilding() {
		CrosshairShapeCache cache = new CrosshairShapeCache();

		CrosshairShapeCache.Shape first = cache.get(CrosshairStyle.CROSS, 5, 1, 2);
		CrosshairShapeCache.Shape second = cache.get(CrosshairStyle.CROSS, 5, 1, 2);

		assertThat(second).isSameAs(first);
	}

	@Test
	void shapeMatchesTheGeometryAndItsOutline() {
		CrosshairShapeCache cache = new CrosshairShapeCache();

		CrosshairShapeCache.Shape shape = cache.get(CrosshairStyle.SQUARE, 4, 2, 1);

		assertThat(shape.rects()).isEqualTo(CrosshairShape.rects(CrosshairStyle.SQUARE, 4, 2, 1));
		assertThat(shape.outline()).isEqualTo(CrosshairShape.outline(shape.rects()));
	}

	@Test
	void changingAnySettingRebuildsTheShape() {
		CrosshairShapeCache cache = new CrosshairShapeCache();
		CrosshairShapeCache.Shape cross = cache.get(CrosshairStyle.CROSS, 5, 1, 2);

		assertThat(cache.get(CrosshairStyle.T_SHAPE, 5, 1, 2)).isNotSameAs(cross);
		assertThat(cache.get(CrosshairStyle.T_SHAPE, 6, 1, 2).rects())
			.isEqualTo(CrosshairShape.rects(CrosshairStyle.T_SHAPE, 6, 1, 2));
		assertThat(cache.get(CrosshairStyle.T_SHAPE, 6, 3, 2).rects())
			.isEqualTo(CrosshairShape.rects(CrosshairStyle.T_SHAPE, 6, 3, 2));
		assertThat(cache.get(CrosshairStyle.T_SHAPE, 6, 3, 4).rects())
			.isEqualTo(CrosshairShape.rects(CrosshairStyle.T_SHAPE, 6, 3, 4));
	}
}
