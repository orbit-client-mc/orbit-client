package me.hazch.pvpclient.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;

class StrictJsonTest {

	private static final int DEPTH = 4;

	@Test
	void readsAnObjectWithinTheDepth() {
		JsonElement parsed = StrictJson.parse("{\"a\":{\"b\":[1,{\"c\":\"[[[[[\"}]}}", DEPTH);

		assertThat(parsed.getAsJsonObject().getAsJsonObject("a").getAsJsonArray("b")).hasSize(2);
	}

	@Test
	void refusesNestingDeeperThanAllowedBeforeBuildingATree() {
		String deep = "[".repeat(100_000) + "]".repeat(100_000);

		assertThatThrownBy(() -> StrictJson.parse(deep, DEPTH)).isInstanceOf(JsonParseException.class);
		assertThat(StrictJson.isNestedTooDeeply("{\"a\":[[[1]]]}", DEPTH)).isFalse();
		assertThat(StrictJson.isNestedTooDeeply("{\"a\":[[[[1]]]]}", DEPTH)).isTrue();
	}

	@Test
	void refusesLenientJsonThatCouldHideBrackets() {
		String hidden = "['\"', [[[[[[1]]]]]], '\"']";

		assertThatThrownBy(() -> StrictJson.parse(hidden, DEPTH)).isInstanceOf(JsonParseException.class);
	}

	@Test
	void refusesTextThatIsNotOneJsonValue() {
		assertThatThrownBy(() -> StrictJson.parse("<html>maintenance</html>", DEPTH))
			.isInstanceOf(JsonParseException.class);
		assertThatThrownBy(() -> StrictJson.parse("{} {}", DEPTH)).isInstanceOf(JsonParseException.class);
		assertThatThrownBy(() -> StrictJson.parse("", DEPTH)).isInstanceOf(JsonParseException.class);
	}
}
