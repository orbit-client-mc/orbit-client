package me.hazch.pvpclient.hud.element;

import static org.assertj.core.api.Assertions.assertThat;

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
