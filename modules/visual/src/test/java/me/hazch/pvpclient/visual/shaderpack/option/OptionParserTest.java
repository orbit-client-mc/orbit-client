package me.hazch.pvpclient.visual.shaderpack.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Form;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;
import org.junit.jupiter.api.Test;

class OptionParserTest {

	private static ShaderOption only(String text) {
		List<ShaderOption> options = OptionParser.parse(text);
		assertThat(options).hasSize(1);
		return options.get(0);
	}

	@Test
	void aSwitchIsOnWhenItsDefineIsActive() {
		ShaderOption option = only("#define SSAO // Ambient occlusion\n#ifdef SSAO\n#endif\n");
		assertThat(option.name()).isEqualTo("SSAO");
		assertThat(option.kind()).isEqualTo(Kind.SWITCH);
		assertThat(option.form()).isEqualTo(Form.DEFINE);
		assertThat(option.defaultValue()).isEqualTo("true");
		assertThat(option.comment()).isEqualTo("Ambient occlusion");
	}

	@Test
	void aCommentedOutDefineIsOffByDefault() {
		ShaderOption option = only("// #define BLOOM\n#ifdef BLOOM\n#endif\n");
		assertThat(option.kind()).isEqualTo(Kind.SWITCH);
		assertThat(option.defaultValue()).isEqualTo("false");
	}

	@Test
	void aSwitchNeedsAConditionOnItInTheSameFile() {
		assertThat(OptionParser.parse("#define SSAO\nvoid main() {}\n")).isEmpty();
	}

	@Test
	void ifndefAndDefinedAlsoCount() {
		assertThat(OptionParser.parse("#define A\n#ifndef A\n#endif\n")).hasSize(1);
		assertThat(OptionParser.parse("#define B\n#if defined(B)\n#endif\n")).hasSize(1);
		assertThat(OptionParser.parse("#define C\n#if defined C && 1\n#endif\n")).hasSize(1);
	}

	@Test
	void aValueOptionListsItsAllowedValues() {
		ShaderOption option = only("#define SHADOW_DARKNESS 0.10 // How dark shadows are [0.05 0.10 0.20]\n");
		assertThat(option.kind()).isEqualTo(Kind.VALUE);
		assertThat(option.defaultValue()).isEqualTo("0.10");
		assertThat(option.values()).containsExactly("0.05", "0.10", "0.20");
		assertThat(option.comment()).isEqualTo("How dark shadows are");
	}

	@Test
	void aDefaultMissingFromTheListIsAddedFirst() {
		ShaderOption option = only("#define QUALITY 3 // [1 2]\n");
		assertThat(option.values()).containsExactly("3", "1", "2");
	}

	@Test
	void aDefineWithAValueButNoListIsNotAnOption() {
		assertThat(OptionParser.parse("#define PI 3.14159\n#define TWO_PI 6.28 // twice pi\n")).isEmpty();
	}

	@Test
	void indentedLinesAreRecognised() {
		ShaderOption option = only("\t#define FOG 2 // [1 2 3]\n");
		assertThat(option.defaultValue()).isEqualTo("2");
		assertThat(option.values()).containsExactly("1", "2", "3");
	}

	@Test
	void aKnownConstIsAnOption() {
		ShaderOption option = only("const int shadowMapResolution = 1572; // Shadow map size [1024 1572 2048]\n");
		assertThat(option.name()).isEqualTo("shadowMapResolution");
		assertThat(option.kind()).isEqualTo(Kind.VALUE);
		assertThat(option.form()).isEqualTo(Form.CONST);
		assertThat(option.defaultValue()).isEqualTo("1572");
		assertThat(option.values()).containsExactly("1024", "1572", "2048");
	}

	@Test
	void anUnknownConstIsIgnored() {
		assertThat(OptionParser.parse("const int myOwnThing = 4; // [1 2 3 4]\n")).isEmpty();
	}

	@Test
	void aConstWithoutAListHasNothingToChoose() {
		ShaderOption option = only("const float sunPathRotation = -40.0;\n");
		assertThat(option.values()).isEmpty();
		assertThat(option.hasChoices()).isFalse();
	}

	@Test
	void aBooleanConstTakesTrueOrFalse() {
		ShaderOption option = only("const bool shadowHardwareFiltering = true; // [true false]\n");
		assertThat(option.defaultValue()).isEqualTo("true");
		assertThat(option.values()).containsExactly("true", "false");
	}

	@Test
	void theSameOptionInTwoFilesIsMerged() {
		List<ShaderOption> first = OptionParser.parse("#define SSAO // First\n#ifdef SSAO\n#endif\n");
		List<ShaderOption> second = OptionParser.parse("#define SSAO // Second\n#ifdef SSAO\n#endif\n");
		List<ShaderOption> merged = OptionParser.merge(List.of(first, second));
		assertThat(merged).hasSize(1);
		assertThat(merged.get(0).comment()).isEqualTo("First");
		assertThat(merged.get(0).conflicting()).isFalse();
	}

	@Test
	void filesThatDisagreeOnTheDefaultMarkTheOptionAsConflicting() {
		List<ShaderOption> on = OptionParser.parse("#define SSAO\n#ifdef SSAO\n#endif\n");
		List<ShaderOption> off = OptionParser.parse("// #define SSAO\n#ifdef SSAO\n#endif\n");
		assertThat(OptionParser.merge(List.of(on, off)).get(0).conflicting()).isTrue();
	}

	@Test
	void aSwitchMayBeTestedInAnotherFileOfThePack() {
		String defines = "#define BLOOM // glow\n";
		String tests = "#ifdef BLOOM\n#endif\n";
		assertThat(OptionParser.parse(defines)).isEmpty();
		assertThat(OptionParser.parse(defines, OptionParser.namesTested(tests))).extracting(ShaderOption::name).containsExactly("BLOOM");
	}

	@Test
	void namesTestedIgnoresVeryLongLines() {
		String padded = "#ifdef " + " ".repeat(OptionParser.MAX_LINE_LENGTH) + "HIDDEN\n";
		assertThat(OptionParser.namesTested(padded + "#ifdef SEEN\n")).containsExactly("SEEN");
	}

	@Test
	void aNameDeclaredTwiceInOneFileWithDifferentDefaultsIsConflicting() {
		String text = "// To disable, comment out:\n// #define SSAO\n#define SSAO\n#ifdef SSAO\n#endif\n";
		ShaderOption option = only(text);
		assertThat(option.conflicting()).isTrue();
		assertThat(option.hasChoices()).isFalse();
		assertThat(option.accepts("false")).isFalse();
	}

	@Test
	void aNameDeclaredTwiceWithTheSameDefaultIsNotConflicting() {
		assertThat(only("#define SSAO\n#define SSAO\n#ifdef SSAO\n#endif\n").conflicting()).isFalse();
	}

	@Test
	void adversarialLinesAreParsedInBoundedTime() {
		String constPadding = "const int shadowMapResolution =" + " ".repeat(20_000) + "\n";
		String definedPadding = "defined" + " ".repeat(20_000) + ";\n";
		String unicodeSeparator = "#define A x" + "/".repeat(20_000) + "  y\n";
		for (String text : List.of(constPadding, definedPadding, unicodeSeparator, constPadding.repeat(50))) {
			org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> OptionParser.parse(text));
		}
	}

	@Test
	void aLongButLegitimateConstLineIsStillParsedQuickly() {
		String line = "const int shadowMapResolution =" + " ".repeat(1500) + "1024;\n";
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(5),
			() -> assertThat(OptionParser.parse(line)).hasSize(1));
	}

	@Test
	void mergeKeepsTheOrderOfFirstAppearance() {
		List<ShaderOption> first = OptionParser.parse("#define B // x\n#ifdef B\n#endif\n#define A // y\n#ifdef A\n#endif\n");
		assertThat(OptionParser.merge(List.of(first))).extracting(ShaderOption::name).containsExactly("B", "A");
	}

	@Test
	void aCommentMadeOfOpeningBracketsIsReadInLinearTime() {
		String text = ("#define A // " + "[".repeat(1900) + "\n#ifdef A\n#endif\n").repeat(3000);

		List<ShaderOption> options = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> OptionParser.parse(text));

		assertThat(options).isNotNull();
	}

	@Test
	void theValuesInBracketsAreTheOnesBetweenTheFirstOpeningAndTheNextClosingBracket() {
		ShaderOption option = only("#define LEVEL 2 // How much [1 2 3] of it\n#ifdef LEVEL\n#endif\n");

		assertThat(option.comment()).isEqualTo("How much  of it");
		assertThat(option.values()).containsExactly("1", "2", "3");
	}
}
