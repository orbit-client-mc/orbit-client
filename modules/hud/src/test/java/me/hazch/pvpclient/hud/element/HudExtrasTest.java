package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.hud.HudModule;
import me.hazch.pvpclient.hud.HudOptions;
import org.junit.jupiter.api.Test;

class HudExtrasTest {

	private static final int BASE = 0x123456;

	@Test
	void fpsTurnYellowThenRedAsTheyDrop() {
		assertThat(Warnings.fps(144, BASE)).isEqualTo(BASE);
		assertThat(Warnings.fps(60, BASE)).isEqualTo(BASE);
		assertThat(Warnings.fps(59, BASE)).isEqualTo(Warnings.YELLOW);
		assertThat(Warnings.fps(29, BASE)).isEqualTo(Warnings.RED);
	}

	@Test
	void memoryTurnsRedWhenAlmostFull() {
		assertThat(Warnings.memory(840, 1000, BASE)).isEqualTo(BASE);
		assertThat(Warnings.memory(850, 1000, BASE)).isEqualTo(Warnings.RED);
		assertThat(Warnings.memory(5, 0, BASE)).isEqualTo(BASE);
	}

	@Test
	void anEndingEffectBlinksEveryHalfSecond() {
		assertThat(Warnings.ending(201, 0, BASE)).isEqualTo(BASE);
		assertThat(Warnings.ending(200, 0, BASE)).isEqualTo(Warnings.RED);
		assertThat(Warnings.ending(200, 500, BASE)).isEqualTo(BASE);
		assertThat(Warnings.ending(200, 1000, BASE)).isEqualTo(Warnings.RED);
	}

	@Test
	void coordinatesCanDropTheHeightAndJoinIntoOneLine() {
		assertThat(CoordinatesText.lines(10, 64, -3, true, "Norte", "Plains", false, false))
			.containsExactly("XYZ: 10 64 -3", "Norte", "Bioma: Plains");
		assertThat(CoordinatesText.lines(10, 64, -3, false, "", "", false, false)).containsExactly("XZ: 10 -3");
		assertThat(CoordinatesText.lines(10, 64, -3, true, "Norte", "Plains", true, false))
			.containsExactly("XYZ: 10 64 -3 | Norte | Bioma: Plains");
	}

	@Test
	void coordinatesCanShowOnlyTheValues() {
		assertThat(CoordinatesText.lines(0, 44, 0, true, "Sur", "Plains", true, true))
			.containsExactly("0 44 0 | Sur | Plains");
		assertThat(CoordinatesText.lines(0, 44, 0, false, "", "Plains", false, true))
			.containsExactly("0 0", "Plains");
	}

	@Test
	void clockWritesTheDateDayFirst() {
		assertThat(ClockText.date(LocalDate.of(2026, 3, 7))).isEqualTo("07/03/2026");
	}

	@Test
	void everySettingOfEveryElementIsADeclaredOptionAndShownOnce() {
		Set<Option<?>> declared = Set.copyOf(HudOptions.ALL);
		for (HudElement element : new HudModule().hudElements()) {
			List<Setting> shown = new ArrayList<>(element.generalSettings());
			shown.addAll(element.settings());

			assertThat(declared).as(element.id()).containsAll(shown.stream().<Option<?>>map(Setting::option).toList());
			assertThat(declared).as(element.id()).containsAll(element.frame().options());
			assertThat(shown).as(element.id()).extracting(Setting::option).doesNotHaveDuplicates();
		}
	}

	@Test
	void noTwoOptionsShareAKey() {
		Set<String> paths = new HashSet<>();

		assertThat(HudOptions.ALL).allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
	}

	@Test
	void everyElementOffersTheSameBoxAndTextSettingsFirst() {
		for (HudElement element : new HudModule().hudElements()) {
			assertThat(element.generalSettings()).as(element.id()).extracting(Setting::label)
				.contains("Fondo", "Color del fondo", "Borde", "Color del texto", "Sombra del texto", "Arcoíris")
				.first().isEqualTo("Fondo");
		}
	}
}
