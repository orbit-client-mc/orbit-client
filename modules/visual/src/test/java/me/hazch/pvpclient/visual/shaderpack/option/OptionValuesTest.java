package me.hazch.pvpclient.visual.shaderpack.option;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OptionValuesTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse(String.join("\n",
		"#define SSAO // Ambient occlusion",
		"#ifdef SSAO",
		"#endif",
		"// #define BLOOM",
		"#ifdef BLOOM",
		"#endif",
		"#define QUALITY 2 // [1 2 3]",
		"const int shadowMapResolution = 1024; // [1024 2048]",
		""));

	private static ShaderOption option(String name) {
		return OPTIONS.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void usesTheDefaultWhenNothingWasChosen() {
		OptionValues values = OptionValues.empty();
		assertThat(values.valueOf(option("SSAO"))).isEqualTo("true");
		assertThat(values.valueOf(option("QUALITY"))).isEqualTo("2");
		assertThat(values.isOn(option("BLOOM"))).isFalse();
	}

	@Test
	void withReturnsACopyAndKeepsTheOriginal() {
		OptionValues original = OptionValues.empty();
		OptionValues changed = original.with("QUALITY", "3");
		assertThat(changed.valueOf(option("QUALITY"))).isEqualTo("3");
		assertThat(original.valueOf(option("QUALITY"))).isEqualTo("2");
	}

	@Test
	void onlySwitchesThatAreOnAndValuesBecomeMacros() {
		Map<String, String> macros = OptionValues.empty().with("BLOOM", "true").macros(OPTIONS);
		assertThat(macros).containsEntry("SSAO", "").containsEntry("BLOOM", "").containsEntry("QUALITY", "2");
		assertThat(OptionValues.empty().with("SSAO", "false").macros(OPTIONS)).doesNotContainKey("SSAO");
	}

	@Test
	void constsAreNotMacros() {
		assertThat(OptionValues.empty().macros(OPTIONS)).doesNotContainKey("shadowMapResolution");
	}

	@Test
	void serializedValuesAreReadBack() {
		OptionValues chosen = OptionValues.empty().with("QUALITY", "3").with("BLOOM", "true");
		OptionValues read = OptionValues.parse(chosen.serialize(), OPTIONS);
		assertThat(read).isEqualTo(chosen);
	}

	@Test
	void serializedTextIsSortedAndOneLinePerValue() {
		String text = OptionValues.empty().with("QUALITY", "3").with("BLOOM", "true").serialize();
		assertThat(text).isEqualTo("BLOOM=true\nQUALITY=3\n");
	}

	@Test
	void aValueThatIsNotPlainIsNeverWrittenIntoAConstWithoutAList() {
		ShaderOption bare = OptionParser.parse("const int shadowMapResolution = 1024;\n").get(0);
		OptionValues hostile = OptionValues.empty().with("shadowMapResolution", "1; void evil() {}");
		assertThat(bare.accepts("2048")).isTrue();
		assertThat(bare.accepts("-40.0")).isTrue();
		assertThat(bare.accepts("1; void evil() {}")).isFalse();
		assertThat(bare.accepts("1\n#define X")).isFalse();
		assertThat(hostile.valueOf(bare)).isEqualTo("1024");
		assertThat(OptionApplier.apply("const int shadowMapResolution = 1024;\n", List.of(bare), hostile))
			.isEqualTo("const int shadowMapResolution = 1024;\n");
	}

	@Test
	void aHostileSavedFileCannotSmuggleCodeInEither() {
		ShaderOption bare = OptionParser.parse("const int shadowMapResolution = 1024;\n").get(0);
		OptionValues read = OptionValues.parse("shadowMapResolution=1; void evil() {}\nshadowMapResolution=4096\n", List.of(bare));
		assertThat(read.valueOf(bare)).isEqualTo("4096");
		assertThat(OptionValues.parse("shadowMapResolution=1; void evil() {}\n", List.of(bare))).isEqualTo(OptionValues.empty());
	}

	@Test
	void aSwitchOnlyAcceptsTrueOrFalseAndAListedValueMustBeInTheList() {
		assertThat(option("SSAO").accepts("true")).isTrue();
		assertThat(option("SSAO").accepts("yes")).isFalse();
		assertThat(option("QUALITY").accepts("3")).isTrue();
		assertThat(option("QUALITY").accepts("4")).isFalse();
	}

	@Test
	void anOptionThatCannotBeChangedKeepsItsDefaultWhateverWasChosen() {
		ShaderOption conflicting = OptionParser.parse("// #define SSAO\n#define SSAO\n#ifdef SSAO\n#endif\n").get(0);
		OptionValues chosen = OptionValues.empty().with("SSAO", "true");
		assertThat(conflicting.conflicting()).isTrue();
		assertThat(chosen.valueOf(conflicting)).isEqualTo(conflicting.defaultValue());
		assertThat(chosen.macros(List.of(conflicting)).containsKey("SSAO")).isEqualTo(conflicting.defaultValue().equals("true"));
		assertThat(OptionValues.parse("SSAO=true\n", List.of(conflicting))).isEqualTo(OptionValues.empty());
	}

	@Test
	void readingIgnoresUnknownNamesAndInvalidValues() {
		String saved = "QUALITY=9\nNOPE=1\nSSAO=maybe\nBLOOM=true\n# a comment\n\nbroken line\n";
		OptionValues read = OptionValues.parse(saved, OPTIONS);
		assertThat(read.valueOf(option("QUALITY"))).isEqualTo("2");
		assertThat(read.valueOf(option("SSAO"))).isEqualTo("true");
		assertThat(read.isOn(option("BLOOM"))).isTrue();
	}
}
