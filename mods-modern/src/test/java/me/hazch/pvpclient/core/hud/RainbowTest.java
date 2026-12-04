package me.hazch.pvpclient.core.hud;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class RainbowTest {

	private static final long TURN = 6000;

	private static RainbowLook look(RainbowStyle style) {
		return new RainbowLook(style, RainbowPalette.FULL, HudRainbow.DEFAULT_SPEED);
	}

	@Test
	void theDefaultSpeedTurnsOnceEverySixSeconds() {
		RainbowLook solid = look(RainbowStyle.SOLID);

		assertThat(solid.color(0, 0, 0)).isEqualTo(0xFF0000);
		assertThat(solid.color(TURN, 0, 0)).isEqualTo(0xFF0000);
		assertThat(solid.color(TURN / 3, 0, 0)).isEqualTo(0x00FF00);
	}

	@Test
	void doubleTheSpeedTurnsInHalfTheTime() {
		RainbowLook fast = new RainbowLook(RainbowStyle.SOLID, RainbowPalette.FULL, 2 * HudRainbow.DEFAULT_SPEED);

		assertThat(fast.color(TURN / 6, 0, 0)).isEqualTo(0x00FF00);
	}

	@Test
	void aSolidRainbowIsTheSameEverywhere() {
		RainbowLook solid = look(RainbowStyle.SOLID);

		assertThat(solid.color(500, 80, 3)).isEqualTo(solid.color(500, 0, 0));
		assertThat(solid.variesAlongALine()).isFalse();
	}

	@Test
	void aWaveChangesAlongTheLineAndRepeatsEveryWaveWidth() {
		RainbowLook wave = look(RainbowStyle.WAVE);

		assertThat(wave.variesAlongALine()).isTrue();
		assertThat(wave.color(500, 30, 0)).isNotEqualTo(wave.color(500, 0, 0));
		assertThat(wave.color(500, RainbowLook.WAVE_WIDTH, 0)).isEqualTo(wave.color(500, 0, 0));
	}

	@Test
	void theWaveMovesToTheRight() {
		RainbowLook wave = look(RainbowStyle.WAVE);
		int quarterWave = (int) RainbowLook.WAVE_WIDTH / 4;

		// What shows at the left now shows a quarter of a wave further right a quarter of a turn later.
		assertThat(wave.color(TURN / 4, quarterWave, 0)).isEqualTo(wave.color(0, 0, 0));
	}

	@Test
	void byLinesEachLineHasItsOwnColour() {
		RainbowLook lines = look(RainbowStyle.LINES);

		assertThat(lines.color(0, 0, 1)).isNotEqualTo(lines.color(0, 0, 0));
		assertThat(lines.color(0, 90, 1)).isEqualTo(lines.color(0, 0, 1));
	}

	@Test
	void stepsHoldAColourAndThenJump() {
		RainbowLook steps = look(RainbowStyle.STEPS);
		long step = TURN / RainbowLook.STEPS_PER_TURN;

		assertThat(steps.color(step - 1, 0, 0)).isEqualTo(steps.color(0, 0, 0));
		assertThat(steps.color(step, 0, 0)).isNotEqualTo(steps.color(0, 0, 0));
	}

	@Test
	void warmColoursNeverTurnBlueAndCoolOnesNeverTurnRed() {
		for (int i = 0; i <= 100; i++) {
			int warm = RainbowPalette.WARM.rgb(i / 100.0F);
			int cool = RainbowPalette.COOL.rgb(i / 100.0F);
			assertThat(warm >> 16 & 0xFF).as("red of warm %d", i).isEqualTo(0xFF);
			assertThat(cool & 0xFF).as("blue of cool %d", i).isGreaterThan(cool >> 16 & 0xFF);
		}
	}

	@Test
	void pastelColoursAreLight() {
		int pastel = RainbowPalette.PASTEL.rgb(0);

		assertThat(pastel >> 8 & 0xFF).isGreaterThan(100);
		assertThat(pastel & 0xFF).isGreaterThan(100);
	}

	@Test
	void eachElementDeclaresItsOwnRainbowOptions() {
		assertThat(HudRainbow.of("hud", "fps").options()).extracting(Option::path).containsExactly("hud.fpsChromaSync",
			"hud.fpsChromaStyle", "hud.fpsChromaPalette", "hud.fpsChromaSpeed");
	}

	@Test
	void everyElementStartsInStepWithTheRestAsBefore() {
		assertThat(HudRainbow.of("hud", "fps").sync()).isEqualTo(RainbowSync.GLOBAL);
	}

	@Test
	void theSharedOptionsAreDeclaredOnceAndNeverByAnElement() {
		List<String> shared = HudRainbow.sharedOptions().stream().map(Option::path).toList();
		List<String> ofAnElement = HudTextStyle.of("hud", "fps", 0xFFFFFF).options().stream().map(Option::path).toList();

		assertThat(shared).hasSize(12).doesNotHaveDuplicates().doesNotContainAnyElementsOf(ofAnElement);
	}

	@Test
	void eachSharedChoiceHasItsOwnSettingsAndIndividualHasNone() {
		assertThat(HudRainbow.sharedSettings(RainbowSync.INDIVIDUAL)).isEmpty();
		List<String> paths = Stream.of(RainbowSync.GLOBAL, RainbowSync.GROUP_A, RainbowSync.GROUP_B, RainbowSync.GROUP_C)
			.flatMap(sync -> HudRainbow.sharedSettings(sync).stream())
			.map(setting -> setting.option().path())
			.toList();

		assertThat(paths).containsExactlyInAnyOrderElementsOf(
			HudRainbow.sharedOptions().stream().map(Option::path).toList());
	}

	@Test
	void theRainbowChoicesOnlyShowWhileTheRainbowIsOn() {
		List<Setting> settings = HudTextStyle.of("hud", "fps", 0xFFFFFF).settings();

		assertThat(settings).filteredOn(Setting::isShown).extracting(setting -> setting.option().key())
			.containsExactly("fpsColor", "fpsShadow", "fpsChroma");
	}
}
