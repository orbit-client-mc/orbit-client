package me.hazch.pvpclient.visual.shaderpack.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import org.junit.jupiter.api.Test;

/** Profiles can copy other profiles: the depth is capped, so the breadth must be too. */
class ProfileResolverFanOutTest {

	private static final Duration LIMIT = Duration.ofSeconds(5);
	private static final List<ShaderOption> OPTIONS = OptionParser.parse("#define SSAO\n#ifdef SSAO\n#endif\n");

	private static ShaderProperties props(String text) {
		return ShaderProperties.parse(text, Map.of(), Map.of());
	}

	@Test
	void tenCopiesPerLevelEightLevelsDeepIsStopped() {
		StringBuilder text = new StringBuilder();
		for (int level = 0; level < 8; level++) {
			text.append("profile.P").append(level).append('=').append(("profile.P" + (level + 1) + " ").repeat(10)).append('\n');
		}
		text.append("profile.P8=SSAO !SSAO\n");
		ShaderProperties properties = props(text.toString());
		ProfileResolver.Result result = assertTimeoutPreemptively(LIMIT,
			() -> ProfileResolver.apply(properties, "P0", OptionValues.empty(), OPTIONS));
		assertThat(result.optionsSet()).isLessThanOrEqualTo(ProfileResolver.MAX_ITEMS);
	}

	@Test
	void aProfileThatCopiesAnotherAHundredThousandTimesIsStopped() {
		String text = "profile.P0=" + "profile.P1 ".repeat(100_000) + "\nprofile.P1=SSAO !SSAO\n";
		ShaderProperties properties = props(text);
		ProfileResolver.Result result = assertTimeoutPreemptively(LIMIT,
			() -> ProfileResolver.apply(properties, "P0", OptionValues.empty(), OPTIONS));
		assertThat(result.optionsSet()).isLessThanOrEqualTo(ProfileResolver.MAX_ITEMS);
	}

	@Test
	void findingTheCurrentProfileLooksAtFewProfiles() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < 2_000; i++) {
			text.append("profile.P").append(i).append("=SSAO !SSAO\n");
		}
		ShaderProperties properties = props(text.toString());
		assertTimeoutPreemptively(LIMIT, () -> ProfileResolver.current(properties, OptionValues.empty(), OPTIONS));
	}

	@Test
	void aSmallProfileTreeStillAppliesEverything() {
		ShaderProperties properties = props("profile.A=profile.B profile.B\nprofile.B=SSAO\n");
		ProfileResolver.Result result = ProfileResolver.apply(properties, "A", OptionValues.empty(), OPTIONS);
		assertThat(result.optionsSet()).isEqualTo(2);
	}
}
