package me.hazch.pvpclient.scoreboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import me.hazch.pvpclient.core.module.Setting;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class ScoreboardModuleTest {

	@Test
	void offersHidingTheSidebarOffByDefault() {
		ModuleRegistry registry = new ModuleRegistry(List.of(new ScoreboardModule()));

		assertThat(registry.featuresOf(List.of("scoreboard")))
			.extracting(entry -> entry.key(), entry -> entry.feature().category(),
				entry -> ((Feature.Toggle) entry.feature()).option().defaultValue())
			.containsExactly(Tuple.tuple("scoreboard.hideScoreboard", FeatureCategory.HUD, false));
	}

	@Test
	void theElementStartsHiddenOnTheRightSoVanillaKeepsDrawing() {
		HudElement element = new ScoreboardModule().hudElements().get(0);

		assertThat(element.id()).isEqualTo("scoreboard");
		assertThat(element.defaultPlacement().visible()).isFalse();
		assertThat(element.defaultPlacement().anchor()).isEqualTo(HudAnchor.MIDDLE_RIGHT);
	}

	@Test
	void everySettingIsADeclaredOptionAndShownOnce() {
		Set<Option<?>> declared = Set.copyOf(new ScoreboardModule().options());
		HudElement element = new ScoreboardModule().hudElements().get(0);
		List<Setting> shown = new ArrayList<>(element.generalSettings());
		shown.addAll(element.settings());

		assertThat(declared).containsAll(shown.stream().<Option<?>>map(Setting::option).toList());
		assertThat(declared).containsAll(element.frame().options());
		assertThat(shown).extracting(Setting::option).doesNotHaveDuplicates();
	}

	@Test
	void noTwoOptionsShareAKey() {
		Set<String> paths = new HashSet<>();

		assertThat(new ScoreboardModule().options())
			.allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
	}

	@Test
	void findsItsOwnPlacementUnderTheKeyTheClientGivesIt() {
		ScoreboardModule module = new ScoreboardModule();

		ModuleHudElement registered = new ModuleHudElement(module.id(), module.hudElements().get(0));

		assertThat(registered.key()).isEqualTo(ScoreboardElement.KEY);
	}

	@Test
	void wrapsTheVanillaSidebarLayerWithoutFailing() {
		assertThatCode(() -> new ScoreboardModule().initialize()).doesNotThrowAnyException();
	}
}
