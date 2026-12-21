package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class KeyPainterTest {

	private static final int FILL = 0x80112233;
	private static final int OUTLINE = 0xFFFFFFFF;
	private static final int RAISED_HIGHLIGHT = 0x30FFFFFF;

	private record Rect(int left, int top, int right, int bottom, int color) {

		int area() {
			return (right - left) * (bottom - top);
		}

		boolean overlaps(Rect other) {
			return left < other.right && other.left < right && top < other.bottom && other.top < bottom;
		}
	}

	private final List<Rect> rects = new ArrayList<>();
	private final RectSink sink = (x1, y1, x2, y2, color) -> rects.add(
		new Rect(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2), color));

	@Test
	void aFilledKeyIsOneRectangleOverTheWholeBox() {
		int labelShift = KeyPainter.box(sink, KeyStyle.FILLED, 2, 3, 20, 22, FILL, OUTLINE, false);

		assertThat(labelShift).isZero();
		assertThat(rects).containsExactly(new Rect(2, 3, 22, 25, FILL));
	}

	@Test
	void aBareKeyDrawsNothing() {
		KeyPainter.box(sink, KeyStyle.BARE, 0, 0, 20, 20, FILL, OUTLINE, true);

		assertThat(rects).isEmpty();
	}

	/** The raised key's top highlight is meant to lie over its face; nothing else may overlap. */
	@Test
	void noStyleDrawsOverlappingRectanglesBesidesTheRaisedHighlight() {
		for (KeyStyle style : KeyStyle.values()) {
			rects.clear();

			KeyPainter.box(sink, style, 0, 0, 20, 20, FILL, OUTLINE, false);

			List<Rect> solid = rects.stream().filter(rect -> rect.color() != RAISED_HIGHLIGHT).toList();
			for (int i = 0; i < solid.size(); i++) {
				for (int j = i + 1; j < solid.size(); j++) {
					assertThat(solid.get(i).overlaps(solid.get(j))).as(style + " " + i + "/" + j).isFalse();
				}
			}
		}
	}

	@Test
	void anOutlinedKeyCoversItsBoxExactlyOnce() {
		KeyPainter.box(sink, KeyStyle.OUTLINE, 0, 0, 20, 20, FILL, OUTLINE, false);

		assertThat(rects.stream().mapToInt(Rect::area).sum()).isEqualTo(20 * 20);
		assertThat(rects).filteredOn(rect -> rect.color() == OUTLINE).hasSize(4);
	}

	@Test
	void aRaisedKeyLiftsItsLabelUntilPressedThenSinksIt() {
		int up = KeyPainter.box(sink, KeyStyle.RAISED, 0, 0, 20, 20, FILL, OUTLINE, false);
		int down = KeyPainter.box(sink, KeyStyle.RAISED, 0, 0, 20, 20, FILL, OUTLINE, true);

		assertThat(up).isNegative();
		assertThat(down).isPositive();
	}

	@Test
	void anArrowIsATriangleOfOnePixelWideningRows() {
		KeyPainter.arrow(sink, KeyPainter.Direction.UP, 10, 10, OUTLINE);

		assertThat(rects).extracting(Rect::area).containsExactly(1, 3, 5, 7);
		assertThat(rects).extracting(Rect::top).isSorted();
	}
}
