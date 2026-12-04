package me.hazch.pvpclient.visual.shaderpack.lang;

import static org.assertj.core.api.Assertions.assertThat;

import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import org.junit.jupiter.api.Test;

class PackLangTest {

	private static final String EN = String.join("\n",
		"# English",
		"option.BLOOM=Bloom",
		"option.BLOOM.comment=Glow around bright things",
		"option.QUALITY=Quality",
		"value.QUALITY.1=Low",
		"value.QUALITY.2=Medium",
		"prefix.QUALITY=<",
		"suffix.QUALITY=>",
		"screen.LIGHTING=Lighting",
		"screen.LIGHTING.comment=Light and shadows",
		"profile.LOW=Low",
		"profile.comment=Pick one",
		"");

	@Test
	void unknownKeysFallBackToTheNameOrValue() {
		PackLang lang = PackLang.parse("");
		assertThat(lang.optionLabel("SSAO")).isEqualTo("SSAO");
		assertThat(lang.optionComment("SSAO")).isEmpty();
		assertThat(lang.valueLabel("QUALITY", "2")).isEqualTo("2");
		assertThat(lang.screenLabel("LIGHTING")).isEqualTo("LIGHTING");
		assertThat(lang.profileLabel("LOW")).isEqualTo("LOW");
	}

	@Test
	void readsLabelsAndComments() {
		PackLang lang = PackLang.parse(EN);
		assertThat(lang.optionLabel("BLOOM")).isEqualTo("Bloom");
		assertThat(lang.optionComment("BLOOM")).contains("Glow around bright things");
		assertThat(lang.valueLabel("QUALITY", "1")).isEqualTo("Low");
		assertThat(lang.valueLabel("QUALITY", "3")).isEqualTo("3");
		assertThat(lang.prefix("QUALITY")).isEqualTo("<");
		assertThat(lang.suffix("QUALITY")).isEqualTo(">");
		assertThat(lang.screenLabel("LIGHTING")).isEqualTo("Lighting");
		assertThat(lang.screenComment("LIGHTING")).contains("Light and shadows");
		assertThat(lang.profileLabel("LOW")).isEqualTo("Low");
		assertThat(lang.profileComment()).contains("Pick one");
	}

	@Test
	void theRequestedLocaleOverridesEnglishAndEnglishFillsTheGaps() {
		MemoryPack pack = MemoryPack.of(
			"shaders/lang/en_US.lang", "option.BLOOM=Bloom\noption.QUALITY=Quality\n",
			"shaders/lang/es_ar.lang", "option.BLOOM=Resplandor\n");
		PackLang lang = PackLang.load(pack, "es_AR");
		assertThat(lang.optionLabel("BLOOM")).isEqualTo("Resplandor");
		assertThat(lang.optionLabel("QUALITY")).isEqualTo("Quality");
	}

	@Test
	void aPackWithoutLangFilesStillWorks() {
		PackLang lang = PackLang.load(MemoryPack.of("shaders/final.fsh", "x\n"), "en_US");
		assertThat(lang.optionLabel("BLOOM")).isEqualTo("BLOOM");
	}

	@Test
	void blankLinesAndLinesWithoutEqualsAreIgnored() {
		PackLang lang = PackLang.parse("\n   \nnothing here\noption.A = Spaced \n");
		assertThat(lang.optionLabel("A")).isEqualTo("Spaced");
	}
}
