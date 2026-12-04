package me.hazch.pvpclient.visual.shaderpack.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import org.junit.jupiter.api.Test;

class OptionEditorTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse(String.join("\n",
		"#define SSAO // Ambient occlusion",
		"#ifdef SSAO",
		"#endif",
		"#define QUALITY 2 // [1 2 3]",
		"#define SHADOW_RES 1024 // [512 1024 2048 4096]",
		"#define CLASH 1 // [1 2]",
		"#define CLASH 2 // [1 2]",
		""));

	private static ShaderOption option(String name) {
		return OPTIONS.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void aSwitchTogglesWhicheverWayYouStep() {
		OptionValues off = OptionEditor.step(option("SSAO"), OptionValues.empty(), 1);
		assertThat(off.isOn(option("SSAO"))).isFalse();
		assertThat(OptionEditor.step(option("SSAO"), off, -1).isOn(option("SSAO"))).isTrue();
	}

	@Test
	void aValueStepsForwardAndWrapsAround() {
		OptionValues third = OptionEditor.step(option("QUALITY"), OptionValues.empty(), 1);
		assertThat(third.valueOf(option("QUALITY"))).isEqualTo("3");
		assertThat(OptionEditor.step(option("QUALITY"), third, 1).valueOf(option("QUALITY"))).isEqualTo("1");
	}

	@Test
	void aValueStepsBackwardAndWrapsAround() {
		OptionValues first = OptionEditor.step(option("QUALITY"), OptionValues.empty(), -1);
		assertThat(first.valueOf(option("QUALITY"))).isEqualTo("1");
		assertThat(OptionEditor.step(option("QUALITY"), first, -1).valueOf(option("QUALITY"))).isEqualTo("3");
	}

	@Test
	void stepsBackToTheDefaultLeaveNoOverrideBehind() {
		OptionValues changed = OptionEditor.step(option("QUALITY"), OptionValues.empty(), 1);
		OptionValues back = OptionEditor.step(option("QUALITY"), changed, -1);
		assertThat(back.overrides()).isEmpty();
	}

	@Test
	void settingAValueTheOptionRefusesChangesNothing() {
		OptionValues values = OptionValues.empty().with("QUALITY", "3");
		assertThat(OptionEditor.set(option("QUALITY"), values, "9")).isEqualTo(values);
		assertThat(OptionEditor.set(option("QUALITY"), values, "1").valueOf(option("QUALITY"))).isEqualTo("1");
	}

	@Test
	void anOptionThatCannotBeChangedIsLeftAlone() {
		ShaderOption clash = option("CLASH");
		assertThat(clash.hasChoices()).isFalse();
		assertThat(OptionEditor.step(clash, OptionValues.empty(), 1)).isEqualTo(OptionValues.empty());
		assertThat(OptionEditor.canSlide(clash)).isFalse();
	}

	@Test
	void resetDropsTheOverrideOfThatOptionOnly() {
		OptionValues values = OptionValues.empty().with("QUALITY", "3").with("SSAO", "false");
		OptionValues reset = OptionEditor.reset(option("QUALITY"), values);
		assertThat(reset.valueOf(option("QUALITY"))).isEqualTo("2");
		assertThat(reset.isOn(option("SSAO"))).isFalse();
	}

	@Test
	void withoutKeepsTheOriginalAndIgnoresNamesItDoesNotHold() {
		OptionValues values = OptionValues.empty().with("QUALITY", "3");
		assertThat(values.without("QUALITY").overrides()).isEmpty();
		assertThat(values.overrides()).containsEntry("QUALITY", "3");
		assertThat(values.without("NOPE")).isSameAs(values);
	}

	@Test
	void onlyValuesWithSeveralChoicesCanSlide() {
		assertThat(OptionEditor.canSlide(option("SHADOW_RES"))).isTrue();
		assertThat(OptionEditor.canSlide(option("SSAO"))).isFalse();
	}

	@Test
	void theFractionIsThePlaceOfTheValueInTheList() {
		ShaderOption resolution = option("SHADOW_RES");
		assertThat(OptionEditor.fractionOf(resolution, OptionValues.empty())).isCloseTo(1.0 / 3.0, within(1e-9));
		assertThat(OptionEditor.fractionOf(resolution, OptionValues.empty().with("SHADOW_RES", "4096"))).isEqualTo(1.0);
	}

	@Test
	void aFractionPicksTheNearestValueAndIsClamped() {
		ShaderOption resolution = option("SHADOW_RES");
		assertThat(OptionEditor.atFraction(resolution, OptionValues.empty(), 1.0).valueOf(resolution)).isEqualTo("4096");
		assertThat(OptionEditor.atFraction(resolution, OptionValues.empty(), 0.0).valueOf(resolution)).isEqualTo("512");
		assertThat(OptionEditor.atFraction(resolution, OptionValues.empty(), 0.7).valueOf(resolution)).isEqualTo("2048");
		assertThat(OptionEditor.atFraction(resolution, OptionValues.empty(), 7.0).valueOf(resolution)).isEqualTo("4096");
		assertThat(OptionEditor.atFraction(resolution, OptionValues.empty(), -3.0).valueOf(resolution)).isEqualTo("512");
	}
}
