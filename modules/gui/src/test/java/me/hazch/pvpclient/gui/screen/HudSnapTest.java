package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.gui.screen.HudSnap.Kind;
import me.hazch.pvpclient.gui.screen.HudSnap.Line;
import org.junit.jupiter.api.Test;

class HudSnapTest {

	private static final List<Line> SCREEN = List.of(
		new Line(0, 0, 270, Kind.SCREEN), new Line(240, 0, 270, Kind.CENTER), new Line(480, 0, 270, Kind.SCREEN));

	@Test
	void snapsTheCentreToTheScreenCentre() {
		HudSnap.Result result = HudSnap.snap(218, 40, SCREEN, 4);

		assertThat(result.start()).isEqualTo(220);
		assertThat(result.line().kind()).isEqualTo(Kind.CENTER);
	}

	@Test
	void snapsTheEndToTheScreenEdge() {
		HudSnap.Result result = HudSnap.snap(438, 40, SCREEN, 4);

		assertThat(result.start()).isEqualTo(440);
		assertThat(result.snapped()).isTrue();
	}

	@Test
	void staysWhereItIsWhenNothingIsClose() {
		HudSnap.Result result = HudSnap.snap(100, 40, SCREEN, 4);

		assertThat(result.start()).isEqualTo(100);
		assertThat(result.snapped()).isFalse();
	}

	@Test
	void picksTheClosestLine() {
		List<Line> lines = List.of(new Line(98, 0, 1, Kind.ELEMENT), new Line(102, 0, 1, Kind.ELEMENT));

		assertThat(HudSnap.snap(101, 40, lines, 4).start()).isEqualTo(102);
	}

	@Test
	void atEqualDistanceTheFirstLineWins() {
		List<Line> lines = List.of(new Line(104, 0, 1, Kind.ELEMENT), new Line(104, 0, 1, Kind.SCREEN));

		assertThat(HudSnap.snap(101, 40, lines, 4).line().kind()).isEqualTo(Kind.ELEMENT);
	}

	@Test
	void guidesIncludeOtherElementsFirstThenHotbarMarginAndEdges() {
		HudGeometry.Box other = new HudGeometry.Box(10, 20, 30, 40);

		List<Line> vertical = HudGuides.vertical(480, 270, List.of(other));
		List<Line> horizontal = HudGuides.horizontal(480, 270, List.of(other));

		assertThat(vertical.subList(0, 3)).extracting(Line::value).containsExactly(10.0F, 25.0F, 40.0F);
		assertThat(vertical.get(0).from()).isEqualTo(20);
		assertThat(vertical.get(0).to()).isEqualTo(60);
		assertThat(vertical).extracting(Line::value).contains(240.0F, 149.0F, 331.0F, 4.0F, 476.0F, 0.0F, 480.0F);
		assertThat(horizontal).extracting(Line::value).contains(135.0F, 248.0F, 231.0F, 4.0F, 266.0F);
	}

	@Test
	void hotbarGuideMagnetisesAnElementAboveIt() {
		List<Line> horizontal = HudGuides.horizontal(480, 270, List.of());

		HudSnap.Result result = HudSnap.snap(236, 10, horizontal, 3);

		assertThat(result.start() + 10).isEqualTo(248);
		assertThat(result.line().kind()).isEqualTo(Kind.HOTBAR);
	}
}
