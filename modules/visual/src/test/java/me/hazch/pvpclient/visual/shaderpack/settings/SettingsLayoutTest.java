package me.hazch.pvpclient.visual.shaderpack.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsCell.Blank;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsCell.Link;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsCell.ProfileSelector;
import me.hazch.pvpclient.visual.shaderpack.settings.SettingsCell.Setting;
import org.junit.jupiter.api.Test;

class SettingsLayoutTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse(String.join("\n",
		"#define SSAO", "#ifdef SSAO", "#endif",
		"#define BLOOM", "#ifdef BLOOM", "#endif",
		"#define QUALITY 2 // [1 2 3]",
		"#define SHADOWS 1 // [1 2]",
		"#define CLASH 1 // [1 2]",
		"#define CLASH 2 // [1 2]",
		""));

	private static ShaderProperties props(String... lines) {
		return ShaderProperties.parse(String.join("\n", lines) + "\n", Map.of(), Map.of());
	}

	private static ShaderOption option(String name) {
		return OPTIONS.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
	}

	private static List<String> names(List<SettingsCell> cells) {
		List<String> names = new ArrayList<>();
		for (SettingsCell cell : cells) {
			names.add(switch (cell) {
				case Setting setting -> setting.option().name();
				case Link link -> "[" + link.screen() + "]";
				case ProfileSelector profile -> "<profile>";
				case Blank blank -> "<empty>";
			});
		}
		return names;
	}

	@Test
	void withoutAScreenEveryOptionThatCanBeChangedIsListed() {
		List<SettingsCell> cells = SettingsLayout.cells("", OPTIONS, props());
		assertThat(names(cells)).containsExactly("SSAO", "BLOOM", "QUALITY", "SHADOWS");
	}

	@Test
	void theMainScreenKeepsThePacksOrderLinksAndBlanks() {
		ShaderProperties properties = props("screen=QUALITY <empty> [LIGHT] SSAO", "screen.LIGHT=SHADOWS BLOOM");
		assertThat(names(SettingsLayout.cells("", OPTIONS, properties)))
			.containsExactly("QUALITY", "<empty>", "[LIGHT]", "SSAO");
		assertThat(names(SettingsLayout.cells("LIGHT", OPTIONS, properties))).containsExactly("SHADOWS", "BLOOM");
	}

	@Test
	void optionsNoScreenPlacesAreLinkedAtTheEndOfTheMainScreen() {
		ShaderProperties properties = props("screen=QUALITY [LIGHT]", "screen.LIGHT=SHADOWS");
		List<String> main = names(SettingsLayout.cells("", OPTIONS, properties));
		assertThat(main).containsExactly("QUALITY", "[LIGHT]", "[" + SettingsLayout.OTHERS + "]");
		assertThat(names(SettingsLayout.cells(SettingsLayout.OTHERS, OPTIONS, properties))).containsExactly("SSAO", "BLOOM");
	}

	@Test
	void anOptionOnAScreenNothingLinksToCountsAsNotPlaced() {
		ShaderProperties properties = props("screen=QUALITY", "screen.ORPHAN=SSAO");
		assertThat(names(SettingsLayout.cells(SettingsLayout.OTHERS, OPTIONS, properties))).containsExactly("SSAO", "BLOOM", "SHADOWS");
	}

	@Test
	void noLinkToTheOthersWhenThePackShowsThemItselfOrPlacesEverything() {
		assertThat(names(SettingsLayout.cells("", OPTIONS, props("screen=QUALITY *")))).doesNotContain("[" + SettingsLayout.OTHERS + "]");
		assertThat(names(SettingsLayout.cells("", OPTIONS, props("screen=[A]", "screen.A=SSAO BLOOM QUALITY SHADOWS"))))
			.containsExactly("[A]");
		assertThat(names(SettingsLayout.cells("", OPTIONS, props()))).doesNotContain("[" + SettingsLayout.OTHERS + "]");
		assertThat(names(SettingsLayout.cells("", OPTIONS, props("screen=QUALITY [A]", "screen.A=*"))))
			.doesNotContain("[" + SettingsLayout.OTHERS + "]");
	}

	@Test
	void theSubScreensKeepTheirOwnOrder() {
		ShaderProperties properties = props("screen=QUALITY <empty> [LIGHT] SSAO", "screen.LIGHT=SHADOWS BLOOM");
		assertThat(names(SettingsLayout.cells("LIGHT", OPTIONS, properties))).containsExactly("SHADOWS", "BLOOM");
	}

	@Test
	void theStarHoldsTheOptionsNoScreenPlaces() {
		ShaderProperties properties = props("screen=QUALITY [LIGHT] *", "screen.LIGHT=SHADOWS");
		assertThat(names(SettingsLayout.cells("", OPTIONS, properties)))
			.containsExactly("QUALITY", "[LIGHT]", "SSAO", "BLOOM");
	}

	@Test
	void theStarOnASubScreenAlsoMeansNoOthersLinkIsNeeded() {
		ShaderProperties properties = props("screen=[A]", "screen.A=*");
		assertThat(names(SettingsLayout.cells("A", OPTIONS, properties))).containsExactly("SSAO", "BLOOM", "QUALITY", "SHADOWS");
	}

	@Test
	void anOptionOnlyAListedSubScreenPlacesIsNotInTheStar() {
		ShaderProperties properties = props("screen=* [OTHER]", "screen.OTHER=SSAO");
		assertThat(names(SettingsLayout.cells("", OPTIONS, properties))).containsExactly("BLOOM", "QUALITY", "SHADOWS", "[OTHER]");
	}

	@Test
	void unknownOptionsAndScreensAreSkipped() {
		ShaderProperties properties = props("screen=GHOST [NOWHERE] QUALITY");
		assertThat(names(SettingsLayout.cells("", OPTIONS, properties))).contains("QUALITY").doesNotContain("GHOST", "[NOWHERE]");
		assertThat(SettingsLayout.cells("NOWHERE", OPTIONS, properties)).isEmpty();
	}

	@Test
	void anOptionDeclaredTwiceIsListedOnce() {
		List<ShaderOption> twice = new ArrayList<>(OPTIONS);
		twice.add(option("QUALITY"));
		assertThat(names(SettingsLayout.cells("", twice, props()))).containsExactly("SSAO", "BLOOM", "QUALITY", "SHADOWS");
		assertThat(names(SettingsLayout.cells("", twice, props("screen=* QUALITY"))))
			.containsExactly("SSAO", "BLOOM", "SHADOWS", "QUALITY");
	}

	@Test
	void anOptionThePackNamesIsShownEvenIfItCannotBeChanged() {
		ShaderProperties properties = props("screen=CLASH QUALITY *");
		assertThat(names(SettingsLayout.cells("", OPTIONS, properties))).containsExactly("CLASH", "QUALITY", "SSAO", "BLOOM", "SHADOWS");
		assertThat(((Setting) SettingsLayout.cells("", OPTIONS, properties).get(0)).option()).isEqualTo(option("CLASH"));
	}

	@Test
	void theProfileSelectorOnlyAppearsWhenThePackHasProfiles() {
		assertThat(names(SettingsLayout.cells("", OPTIONS, props("screen=<profile> QUALITY")))).startsWith("QUALITY");
		ShaderProperties withProfiles = props("screen=<profile> QUALITY", "profile.LOW=QUALITY=1");
		assertThat(names(SettingsLayout.cells("", OPTIONS, withProfiles))).startsWith("<profile>", "QUALITY");
	}

	@Test
	void withoutAScreenTheProfileSelectorComesFirstIfThereAreProfiles() {
		ShaderProperties withProfiles = props("profile.LOW=QUALITY=1");
		assertThat(names(SettingsLayout.cells("", OPTIONS, withProfiles)))
			.containsExactly("<profile>", "SSAO", "BLOOM", "QUALITY", "SHADOWS");
	}

	@Test
	void columnsAreThePacksOrTwo() {
		assertThat(SettingsLayout.columns("", props())).isEqualTo(2);
		assertThat(SettingsLayout.columns("", props("screen.columns=1"))).isEqualTo(1);
		assertThat(SettingsLayout.columns("LIGHT", props("screen.LIGHT.columns=3"))).isEqualTo(3);
	}
}
