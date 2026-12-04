package me.hazch.pvpclient.visual.shaderpack.option;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class OptionApplierTest {

	private static String apply(String text, OptionValues values) {
		return OptionApplier.apply(text, OptionParser.parse(text), values);
	}

	private static String lines(String... lines) {
		return String.join("\n", lines) + "\n";
	}

	@Test
	void aSwitchThatIsOffGetsItsDefineCommentedOut() {
		String text = lines("#define SSAO // Ambient occlusion", "#ifdef SSAO", "#endif");
		assertThat(apply(text, OptionValues.empty().with("SSAO", "false")))
			.isEqualTo(lines("// #define SSAO // Ambient occlusion", "#ifdef SSAO", "#endif"));
	}

	@Test
	void aSwitchThatIsOnGetsItsDefineRestored() {
		String text = lines("// #define BLOOM", "#ifdef BLOOM", "#endif");
		assertThat(apply(text, OptionValues.empty().with("BLOOM", "true")))
			.isEqualTo(lines("#define BLOOM", "#ifdef BLOOM", "#endif"));
	}

	@Test
	void anUntouchedSwitchKeepsItsText() {
		String text = lines("#define SSAO // Ambient occlusion", "#ifdef SSAO", "#endif");
		assertThat(apply(text, OptionValues.empty())).isEqualTo(text);
	}

	@Test
	void aValueOptionGetsTheChosenValueAndKeepsItsComment() {
		String text = lines("#define QUALITY 2 // How good [1 2 3]");
		assertThat(apply(text, OptionValues.empty().with("QUALITY", "3")))
			.isEqualTo(lines("#define QUALITY 3 // How good [1 2 3]"));
	}

	@Test
	void indentationIsKept() {
		String text = lines("\t#define QUALITY 2 // [1 2 3]");
		assertThat(apply(text, OptionValues.empty().with("QUALITY", "1"))).isEqualTo(lines("\t#define QUALITY 1 // [1 2 3]"));
	}

	@Test
	void aConstGetsTheChosenValue() {
		String text = lines("const int shadowMapResolution = 1024; // Size [1024 2048]");
		assertThat(apply(text, OptionValues.empty().with("shadowMapResolution", "2048")))
			.isEqualTo(lines("const int shadowMapResolution = 2048; // Size [1024 2048]"));
	}

	@Test
	void aSwitchDeclaredInOneFileIsToggledInEveryFileThatDefinesIt() {
		List<ShaderOption> pack = OptionParser.parse(lines("#define SSAO", "#ifdef SSAO", "#endif"));
		String other = lines("#define SSAO", "float x;");
		assertThat(OptionApplier.apply(other, pack, OptionValues.empty().with("SSAO", "false")))
			.isEqualTo(lines("// #define SSAO", "float x;"));
	}

	@Test
	void aTextThatNothingChangesIsReturnedExactlyAsItWas() {
		String windows = "#define SSAO\r\n#ifdef SSAO\r\n#endif\r\nvoid main() {}";
		assertThat(apply(windows, OptionValues.empty())).isSameAs(windows);
	}

	@Test
	void aValueDefineWithoutAListIsNotRewritten() {
		List<ShaderOption> pack = OptionParser.parse(lines("#define QUALITY 2 // [1 2 3]"));
		String other = lines("#define QUALITY 2");
		assertThat(OptionApplier.apply(other, pack, OptionValues.empty().with("QUALITY", "3"))).isEqualTo(other);
	}

	@Test
	void aLineTooLongToBeADeclarationIsLeftAlone() {
		List<ShaderOption> pack = OptionParser.parse(lines("#define SSAO", "#ifdef SSAO", "#endif"));
		String long_ = "#define SSAO " + "/".repeat(OptionParser.MAX_LINE_LENGTH);
		assertThat(OptionApplier.apply(long_, pack, OptionValues.empty().with("SSAO", "false"))).isEqualTo(long_);
	}

	@Test
	void aConflictingOptionIsLeftAlone() {
		List<ShaderOption> conflict = OptionParser.merge(List.of(
			OptionParser.parse(lines("#define SSAO", "#ifdef SSAO", "#endif")),
			OptionParser.parse(lines("// #define SSAO", "#ifdef SSAO", "#endif"))));
		String text = lines("#define SSAO", "#ifdef SSAO", "#endif");
		assertThat(OptionApplier.apply(text, conflict, OptionValues.empty().with("SSAO", "false"))).isEqualTo(text);
	}

	@Test
	void textWithoutOptionsPassesThrough() {
		String text = lines("void main() {", "\tgl_FragColor = vec4(1.0);", "}");
		assertThat(apply(text, OptionValues.empty())).isEqualTo(text);
	}
}
