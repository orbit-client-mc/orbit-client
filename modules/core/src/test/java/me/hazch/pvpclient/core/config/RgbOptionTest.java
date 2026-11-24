package me.hazch.pvpclient.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.google.gson.JsonPrimitive;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class RgbOptionTest {

	private static final Option.Rgb COLOR = Option.rgb("hud", "color", 0xFFAA00);

	@Test
	void encodesAsLowerCaseHex() {
		assertThat(COLOR.encode(0x12ABEF)).isEqualTo(new JsonPrimitive("#12abef"));
	}

	@Test
	void decodesHexInEitherCase() {
		assertThat(COLOR.decode(new JsonPrimitive("#12ABef"))).contains(0x12ABEF);
	}

	@Test
	void rejectsMalformedValues() {
		assertThat(COLOR.decode(new JsonPrimitive("12abef"))).isEmpty();
		assertThat(COLOR.decode(new JsonPrimitive("#12abe"))).isEmpty();
		assertThat(COLOR.decode(new JsonPrimitive("#gggggg"))).isEmpty();
		assertThat(COLOR.decode(new JsonPrimitive("#-12345"))).isEmpty();
		assertThat(COLOR.decode(new JsonPrimitive(16777215))).isEmpty();
		assertThat(COLOR.accepts(0x1000000)).isFalse();
	}

	@Test
	void rejectsAnOutOfRangeDefault() {
		assertThatIllegalArgumentException().isThrownBy(() -> Option.rgb("hud", "color", -1));
	}

	@Test
	void settingWritesValuesWithItsUnit() {
		Setting setting = Setting.of(Option.intRange("hud", "opacity", 0, 100, 40), "Opacidad", "%");

		assertThat(setting.valueText().apply(40)).isEqualTo("40 %");
	}

	@Test
	void settingRejectsABlankLabel() {
		assertThatIllegalArgumentException().isThrownBy(() -> Setting.of(COLOR, " "));
	}
}
