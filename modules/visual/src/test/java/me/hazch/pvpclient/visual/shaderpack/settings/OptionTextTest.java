package me.hazch.pvpclient.visual.shaderpack.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.lang.PackLang;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import org.junit.jupiter.api.Test;

class OptionTextTest {

	private static final List<ShaderOption> OPTIONS = OptionParser.parse(String.join("\n",
		"#define SSAO // Ambient occlusion",
		"#ifdef SSAO",
		"#endif",
		"#define QUALITY 2 // [1 2 3]",
		"#define BLANK 1 // [1 2]",
		""));

	private static ShaderOption option(String name) {
		return OPTIONS.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
	}

	@Test
	void aSwitchReadsOnOrOffWhenThePackDoesNotTranslateIt() {
		PackLang lang = PackLang.parse("");
		assertThat(OptionText.line(option("SSAO"), OptionValues.empty(), lang)).isEqualTo("SSAO: ON");
		assertThat(OptionText.line(option("SSAO"), OptionValues.empty().with("SSAO", "false"), lang)).endsWith("SSAO: OFF");
	}

	@Test
	void theLabelValueLabelPrefixAndSuffixAreJoined() {
		PackLang lang = PackLang.parse(String.join("\n",
			"option.QUALITY=Quality", "value.QUALITY.2=Medium", "prefix.QUALITY=<", "suffix.QUALITY=>", ""));
		assertThat(OptionText.line(option("QUALITY"), OptionValues.empty(), lang)).isEqualTo("Quality: <Medium>");
	}

	@Test
	void aTranslatedSwitchValueIsUsed() {
		PackLang lang = PackLang.parse("value.SSAO.true=Yes\n");
		assertThat(OptionText.line(option("SSAO"), OptionValues.empty(), lang)).isEqualTo("SSAO: Yes");
	}

	@Test
	void anOptionChangedFromItsDefaultIsMarkedYellow() {
		PackLang lang = PackLang.parse("");
		OptionValues changed = OptionValues.empty().with("QUALITY", "3");
		assertThat(OptionText.line(option("QUALITY"), changed, lang)).startsWith("§e").endsWith("QUALITY: 3");
		assertThat(OptionText.isChanged(option("QUALITY"), changed)).isTrue();
		assertThat(OptionText.isChanged(option("QUALITY"), OptionValues.empty())).isFalse();
	}

	@Test
	void colourCodesInThePacksTextAreNotShownAsQuestionMarks() {
		PackLang lang = PackLang.parse("option.QUALITY=§bQuality§r\nvalue.QUALITY.2=§aMedium\n");
		assertThat(OptionText.line(option("QUALITY"), OptionValues.empty(), lang)).isEqualTo("Quality: Medium");
	}

	@Test
	void theTooltipIsThePacksTextOrElseTheCommentInTheSource() {
		PackLang lang = PackLang.parse("option.QUALITY.comment=§7How good it looks\n");
		assertThat(OptionText.comment(option("QUALITY"), lang)).contains("How good it looks");
		assertThat(OptionText.comment(option("SSAO"), PackLang.parse(""))).contains("Ambient occlusion");
		assertThat(OptionText.comment(option("BLANK"), PackLang.parse(""))).isEmpty();
	}
}
