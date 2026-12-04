package me.hazch.pvpclient.visual.shaderpack.properties;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.properties.ScreenEntry.Kind;
import org.junit.jupiter.api.Test;

class ShaderPropertiesTest {

	private static ShaderProperties parse(String text) {
		return ShaderProperties.parse(text, Map.of("MC_VERSION", "10809"), Map.of());
	}

	private static String lines(String... lines) {
		return String.join("\n", lines) + "\n";
	}

	@Test
	void readsKeysAndValues() {
		ShaderProperties properties = parse(lines("clouds=off", "sun = false", "# comment", "not a property"));
		assertThat(properties.get("clouds")).contains("off");
		assertThat(properties.get("sun")).contains("false");
		assertThat(properties.get("missing")).isEmpty();
	}

	@Test
	void aBackslashContinuesTheValueOnTheNextLine() {
		ShaderProperties properties = parse(lines("screen = SSAO \\", "   BLOOM \\", "   [LIGHTING]"));
		assertThat(properties.get("screen")).contains("SSAO BLOOM [LIGHTING]");
	}

	@Test
	void flagsParseTrueAndFalseAndFallBackToTheDefault() {
		ShaderProperties properties = parse(lines("oldLighting=true", "sun=false", "moon=maybe"));
		assertThat(properties.flag("oldLighting", false)).isTrue();
		assertThat(properties.flag("sun", true)).isFalse();
		assertThat(properties.flag("moon", true)).isTrue();
		assertThat(properties.flag("vignette", true)).isTrue();
	}

	@Test
	void theMainScreenAndNamedScreensListTheirEntries() {
		ShaderProperties properties = parse(lines(
			"screen=<profile> <empty> SSAO [LIGHTING] *",
			"screen.LIGHTING=SHADOW_DARKNESS BLOOM"));
		assertThat(properties.screen("")).extracting(ScreenEntry::kind)
			.containsExactly(Kind.PROFILE, Kind.EMPTY, Kind.OPTION, Kind.SCREEN, Kind.REST);
		assertThat(properties.screen("")).extracting(ScreenEntry::name).containsExactly("", "", "SSAO", "LIGHTING", "");
		assertThat(properties.screen("LIGHTING")).extracting(ScreenEntry::name).containsExactly("SHADOW_DARKNESS", "BLOOM");
		assertThat(properties.screen("NOPE")).isEmpty();
		assertThat(properties.screenNames()).containsExactly("LIGHTING");
	}

	@Test
	void screenColumnsDefaultToTwo() {
		ShaderProperties properties = parse(lines("screen.columns=3", "screen.LIGHTING=A B", "screen.LIGHTING.columns=1", "screen.OTHER=C"));
		assertThat(properties.screenColumns("")).isEqualTo(3);
		assertThat(properties.screenColumns("LIGHTING")).isEqualTo(1);
		assertThat(properties.screenColumns("OTHER")).isEqualTo(2);
		assertThat(properties.screenNames()).containsExactly("LIGHTING", "OTHER");
	}

	@Test
	void slidersAreListed() {
		assertThat(parse("sliders=SHADOW_DARKNESS FOG_DENSITY\n").sliders()).containsExactlyInAnyOrder("SHADOW_DARKNESS", "FOG_DENSITY");
		assertThat(parse("").sliders()).isEmpty();
	}

	@Test
	void profilesKeepTheirItemsInOrder() {
		ShaderProperties properties = parse(lines(
			"profile.LOW=SSAO:false BLOOM !GODRAYS !program.composite1",
			"profile.HIGH=profile.LOW SSAO"));
		assertThat(properties.profiles()).containsOnlyKeys("LOW", "HIGH");
		assertThat(properties.profiles().get("LOW")).containsExactly("SSAO:false", "BLOOM", "!GODRAYS", "!program.composite1");
	}

	@Test
	void programsAreEnabledUnlessTheirConditionIsFalse() {
		String text = lines("program.composite1.enabled=(BLOOM || SSAO) && !GODRAYS");
		Map<String, String> minecraft = Map.of("MC_VERSION", "10809");
		ShaderProperties neither = ShaderProperties.parse(text, minecraft, Map.of());
		ShaderProperties bloom = ShaderProperties.parse(text, minecraft, Map.of("BLOOM", ""));
		ShaderProperties bloomAndRays = ShaderProperties.parse(text, minecraft, Map.of("BLOOM", "", "GODRAYS", ""));
		assertThat(neither.programEnabled("composite2")).isTrue();
		assertThat(bloom.programEnabled("composite1")).isTrue();
		assertThat(neither.programEnabled("composite1")).isFalse();
		assertThat(bloomAndRays.programEnabled("composite1")).isFalse();
	}

	@Test
	void aProgramConditionSeesTheMinecraftMacros() {
		ShaderProperties properties = parse(lines("program.composite1.enabled=MC_VERSION >= 10800"));
		assertThat(properties.programEnabled("composite1")).isTrue();
	}

	@Test
	void aConditionThatCannotBeEvaluatedCountsAsFalseAndIsReported() {
		ShaderProperties properties = parse(lines(
			"program.composite1.enabled=BLOOM & 1",
			"#if 2.5 > 1", "clouds=off", "#endif",
			"sun=true"));
		assertThat(properties.programEnabled("composite1")).isFalse();
		assertThat(properties.get("clouds")).isEmpty();
		assertThat(properties.flag("sun", false)).isTrue();
		assertThat(properties.problems()).isNotEmpty();
	}

	@Test
	void aFileWithUnbalancedDirectivesReadsAsEmptyAndIsReported() {
		ShaderProperties properties = parse(lines("clouds=off", "#if 1", "sun=true"));
		assertThat(properties.get("sun")).isEmpty();
		assertThat(properties.problems()).isNotEmpty();
	}

	@Test
	void aCleanFileHasNoProblems() {
		assertThat(parse(lines("clouds=off", "#ifdef X", "sun=true", "#endif")).problems()).isEmpty();
	}

	@Test
	void proseCommentsStartingWithAHashAreNotDirectives() {
		ShaderProperties properties = parse(lines(
			"# if you enable this, shadows get darker",
			"# define SSAO below to turn it on",
			"clouds=off"));
		assertThat(properties.get("clouds")).contains("off");
		assertThat(properties.problems()).isEmpty();
	}

	@Test
	void theProfilesReturnedCannotBeModified() {
		ShaderProperties properties = parse(lines("profile.LOW=SSAO"));
		org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
			() -> properties.profiles().get("LOW").add("BLOOM"));
	}

	@Test
	void conditionalsUseTheOptionMacrosForOrdinaryKeys() {
		String text = lines("#ifdef SHADOWS", "shadowTerrain=true", "#else", "shadowTerrain=false", "#endif");
		assertThat(ShaderProperties.parse(text, Map.of(), Map.of("SHADOWS", "")).flag("shadowTerrain", false)).isTrue();
		assertThat(ShaderProperties.parse(text, Map.of(), Map.of()).flag("shadowTerrain", true)).isFalse();
	}

	@Test
	void screensAndProfilesIgnoreTheOptionMacros() {
		String text = lines(
			"#ifdef SHADOWS", "screen=A B", "#else", "screen=A", "#endif",
			"#ifdef SHADOWS", "oldLighting=true", "#endif");
		ShaderProperties withOption = ShaderProperties.parse(text, Map.of(), Map.of("SHADOWS", ""));
		assertThat(withOption.screen("")).extracting(ScreenEntry::name).containsExactly("A");
		assertThat(withOption.flag("oldLighting", false)).isFalse();
	}

	@Test
	void minecraftMacrosApplyToEverything() {
		String text = lines("#if MC_VERSION >= 10800", "screen=NEW", "#else", "screen=OLD", "#endif");
		assertThat(parse(text).screen("")).extracting(ScreenEntry::name).containsExactly("NEW");
	}
}
