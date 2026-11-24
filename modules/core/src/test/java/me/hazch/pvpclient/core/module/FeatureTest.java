package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import me.hazch.pvpclient.core.config.Option;
import org.junit.jupiter.api.Test;

class FeatureTest {

	private static final Option.Bool OPTION = Option.bool("pvp", "removeHitDelay", true);

	@Test
	void togglesAreNotAnAdvantageUnlessMarked() {
		Feature.Toggle toggle = Feature.toggle("hitDelay", "Quitar retraso", "Sin espera.", FeatureCategory.PVP, OPTION);

		assertThat(toggle.advantage()).isFalse();
		assertThat(toggle.markedAsAdvantage().advantage()).isTrue();
		assertThat(toggle.markedAsAdvantage().option()).isSameAs(OPTION);
	}

	@Test
	void keysReadTheirLabelWhenAsked() {
		String[] binding = {"F8"};
		Feature.Key key = Feature.key("netOverlay", "Diagnóstico de red", "Ping real.", FeatureCategory.HUD, () -> binding[0]);
		binding[0] = "F9";

		assertThat(key.keyLabel().get()).isEqualTo("F9");
		assertThat(key.advantage()).isFalse();
	}

	@Test
	void rejectsIdsThatAreNotPlainLettersOrDigits() {
		assertThatIllegalArgumentException().isThrownBy(() -> Feature.toggle("hit.delay", "N", "D", FeatureCategory.PVP, OPTION));
		assertThatIllegalArgumentException().isThrownBy(() -> Feature.toggle("", "N", "D", FeatureCategory.PVP, OPTION));
	}

	@Test
	void rejectsBlankOrOverlongText() {
		assertThatIllegalArgumentException().isThrownBy(() -> Feature.toggle("a", " ", "D", FeatureCategory.PVP, OPTION));
		assertThatIllegalArgumentException().isThrownBy(() ->
			Feature.toggle("a", "N", "x".repeat(Feature.MAX_DESCRIPTION + 1), FeatureCategory.PVP, OPTION));
	}

	@Test
	void requiresTheOptionCategoryAndKeyLabel() {
		assertThatNullPointerException().isThrownBy(() -> Feature.toggle("a", "N", "D", FeatureCategory.PVP, null));
		assertThatNullPointerException().isThrownBy(() -> Feature.toggle("a", "N", "D", null, OPTION));
		assertThatNullPointerException().isThrownBy(() -> Feature.key("a", "N", "D", FeatureCategory.HUD, null));
	}
}
