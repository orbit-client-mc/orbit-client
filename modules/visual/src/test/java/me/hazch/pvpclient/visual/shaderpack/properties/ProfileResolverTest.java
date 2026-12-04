package me.hazch.pvpclient.visual.shaderpack.properties;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import org.junit.jupiter.api.Test;

class ProfileResolverTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse(String.join("\n",
		"#define SSAO", "#ifdef SSAO", "#endif",
		"// #define BLOOM", "#ifdef BLOOM", "#endif",
		"#define GODRAYS", "#ifdef GODRAYS", "#endif",
		"#define QUALITY 2 // [1 2 3]",
		""));

	private static ShaderOption option(String name) {
		return OPTIONS.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
	}

	private static ShaderProperties props(String... lines) {
		return ShaderProperties.parse(String.join("\n", lines) + "\n", Map.of(), Map.of());
	}

	@Test
	void valueItemsSetOptionsWithEitherSeparator() {
		ShaderProperties properties = props("profile.P=QUALITY:3 SSAO=false");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "P", OptionValues.empty(), OPTIONS);
		assertThat(result.values().valueOf(option("QUALITY"))).isEqualTo("3");
		assertThat(result.values().isOn(option("SSAO"))).isFalse();
	}

	@Test
	void aBareNameTurnsASwitchOnAndABangTurnsItOff() {
		ShaderProperties properties = props("profile.P=BLOOM !GODRAYS");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "P", OptionValues.empty(), OPTIONS);
		assertThat(result.values().isOn(option("BLOOM"))).isTrue();
		assertThat(result.values().isOn(option("GODRAYS"))).isFalse();
	}

	@Test
	void programsCanBeDisabled() {
		ShaderProperties properties = props("profile.P=!program.composite1 !program.composite2");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "P", OptionValues.empty(), OPTIONS);
		assertThat(result.disabledPrograms()).containsExactlyInAnyOrder("composite1", "composite2");
	}

	@Test
	void aProfileCanCopyAnotherOneAndThenOverrideIt() {
		ShaderProperties properties = props("profile.LOW=SSAO:false BLOOM", "profile.MEDIUM=profile.LOW SSAO");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "MEDIUM", OptionValues.empty(), OPTIONS);
		assertThat(result.values().isOn(option("SSAO"))).isTrue();
		assertThat(result.values().isOn(option("BLOOM"))).isTrue();
	}

	@Test
	void profilesThatCopyEachOtherDoNotLoopForever() {
		ShaderProperties properties = props("profile.A=profile.B", "profile.B=profile.A BLOOM");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "A", OptionValues.empty(), OPTIONS);
		assertThat(result.values().isOn(option("BLOOM"))).isTrue();
	}

	@Test
	void aProfileCopiedTwiceIsAppliedTwice() {
		ShaderProperties properties = props("profile.BASE=QUALITY:3", "profile.X=profile.BASE QUALITY:1 profile.BASE");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "X", OptionValues.empty(), OPTIONS);
		assertThat(result.values().valueOf(option("QUALITY"))).isEqualTo("3");
	}

	@Test
	void profilesNestedUpToTheLimitWorkAndDeeperOnesAreIgnored() {
		java.util.List<String> lines = new java.util.ArrayList<>();
		for (int i = 0; i < 12; i++) {
			lines.add("profile.P" + i + "=" + (i == 11 ? "QUALITY:3" : "profile.P" + (i + 1)));
		}
		ShaderProperties chain = props(lines.toArray(String[]::new));
		assertThat(ProfileResolver.apply(chain, "P0", OptionValues.empty(), OPTIONS).values()).isEqualTo(OptionValues.empty());
		assertThat(ProfileResolver.apply(chain, "P3", OptionValues.empty(), OPTIONS).values().valueOf(option("QUALITY")))
			.isEqualTo("3");
	}

	@Test
	void anOptionThatCannotBeChangedIsNotChangedByAProfile() {
		List<ShaderOption> conflicting = OptionParser.parse("// #define SSAO\n#define SSAO\n#ifdef SSAO\n#endif\n");
		assertThat(conflicting.get(0).conflicting()).isTrue();
		ProfileResolver.Result result = ProfileResolver.apply(props("profile.P=!SSAO"), "P", OptionValues.empty(), conflicting);
		assertThat(result.values()).isEqualTo(OptionValues.empty());
	}

	@Test
	void emptyAndProgramOnlyProfilesAreNeverTheCurrentOne() {
		ShaderProperties properties = props("profile.EMPTY=", "profile.NOPROGRAM=!program.composite1", "profile.LOW=SSAO:false");
		assertThat(ProfileResolver.current(properties, OptionValues.empty(), OPTIONS)).isEmpty();
		assertThat(ProfileResolver.current(properties, OptionValues.empty().with("SSAO", "false"), OPTIONS))
			.isEqualTo(Optional.of("LOW"));
	}

	@Test
	void unknownOptionsAndValuesTheOptionRefusesAreIgnored() {
		ShaderProperties properties = props("profile.P=NOPE:1 QUALITY:9 !NOPE2 profile.MISSING");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "P", OptionValues.empty(), OPTIONS);
		assertThat(result.values()).isEqualTo(OptionValues.empty());
	}

	@Test
	void anUnknownProfileChangesNothing() {
		ProfileResolver.Result result = ProfileResolver.apply(props(), "NOPE", OptionValues.empty(), OPTIONS);
		assertThat(result.values()).isEqualTo(OptionValues.empty());
		assertThat(result.disabledPrograms()).isEmpty();
	}

	@Test
	void theCurrentProfileIsTheFirstOneWhoseItemsAllMatch() {
		ShaderProperties properties = props("profile.LOW=SSAO:false QUALITY:1", "profile.HIGH=SSAO QUALITY:3");
		OptionValues high = OptionValues.empty().with("QUALITY", "3");
		assertThat(ProfileResolver.current(properties, high, OPTIONS)).isEqualTo(Optional.of("HIGH"));
		assertThat(ProfileResolver.current(properties, OptionValues.empty(), OPTIONS)).isEmpty();
	}
}
