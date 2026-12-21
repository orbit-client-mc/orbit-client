package me.hazch.pvpclient.pvp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class PvpModuleTest {

	private final PvpModule module = new PvpModule();

	@Test
	void offersOnlyTheCardsThatVanillaLacks() {
		assertThat(module.features()).extracting(Feature::id)
			.containsExactly("preciseSensitivity", "movementModes", "flySpeed");
	}

	@Test
	void onlyTheFlightSpeedIsMarkedAsAnAdvantage() {
		assertThat(module.features()).filteredOn(Feature::advantage).extracting(Feature::id).containsExactly("flySpeed");
	}

	@Test
	void everyCardSwitchAndSettingIsADeclaredOption() {
		Set<Option<?>> declared = Set.copyOf(module.options());
		for (Feature feature : module.features()) {
			assertThat(declared).as(feature.id()).contains(((Feature.Toggle) feature).option());
			assertThat(declared).as(feature.id())
				.containsAll(feature.settings().stream().<Option<?>>map(Setting::option).toList());
		}
	}

	@Test
	void everySettingOfTheStatusElementIsADeclaredOptionAndShownOnce() {
		Set<Option<?>> declared = Set.copyOf(module.options());
		for (HudElement element : module.hudElements()) {
			List<Setting> shown = new ArrayList<>(element.generalSettings());
			shown.addAll(element.settings());

			assertThat(declared).as(element.id()).containsAll(shown.stream().<Option<?>>map(Setting::option).toList());
			assertThat(declared).as(element.id()).containsAll(element.frame().options());
			assertThat(shown).as(element.id()).extracting(Setting::option).doesNotHaveDuplicates();
		}
	}

	@Test
	void keepsTheOptionKeysOf189() {
		assertThat(module.options()).extracting(Option::key).contains("preciseSensitivity", "sensitivity",
			"verticalSensitivity", "movementModes", "flySpeed", "flySpeedPercent", "movementStatusBrackets");
	}

	@Test
	void noTwoOptionsShareAKey() {
		Set<String> paths = new HashSet<>();

		assertThat(module.options()).allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
	}
}
