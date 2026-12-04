package me.hazch.pvpclient.core.lang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import me.hazch.pvpclient.core.module.Feature;
import org.junit.jupiter.api.Test;

class LangFileTest {

	private static LangFile parse(String json) throws IOException {
		return LangFile.parse(json.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void readsAFlatObjectOfTexts() throws IOException {
		LangFile file = parse("""
			{
			  "feature.pvp.rawInput.name": "Raw input",
			  "feature.pvp.rawInput.description": "  El ratón ignora la aceleración.  "
			}
			""");

		assertThat(file.entries())
			.containsEntry("feature.pvp.rawInput.name", "Raw input")
			.containsEntry("feature.pvp.rawInput.description", "El ratón ignora la aceleración.");
		assertThat(file.skipped()).isZero();
	}

	@Test
	void skipsTextsThatBreakTheCardLimits() throws IOException {
		String longName = "n".repeat(Feature.MAX_NAME + 1);
		String longDescription = "d".repeat(Feature.MAX_DESCRIPTION + 1);
		LangFile file = parse("{\"a.b.name\": \"" + longName + "\", \"a.b.description\": \"" + longDescription
			+ "\", \"a.c.name\": \"ok\"}");

		assertThat(file.entries()).containsOnlyKeys("a.c.name");
		assertThat(file.skipped()).isEqualTo(2);
	}

	@Test
	void skipsBlankTextsFormattingCodesAndOddKeys() throws IOException {
		LangFile file = parse("""
			{"a.b.name": "   ", "a.c.name": "§cRojo", "a.d.name": "line\\nbreak", "bad key": "x", "nodots": "x",
			 "a.e.name": "ok"}
			""");

		assertThat(file.entries()).containsOnlyKeys("a.e.name");
		assertThat(file.skipped()).isEqualTo(5);
	}

	@Test
	void rejectsAnythingButAFlatObjectOfStrings() {
		assertThatThrownBy(() -> parse("{\"a.b.name\": 3}")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("{\"a.b.name\": {\"x\": \"y\"}}")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("[\"a\"]")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("{\"a.b.name\": \"x\"} {}")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("{a.b.name: x}")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("")).isInstanceOf(IOException.class);
	}

	@Test
	void aBrokenEscapeRejectsTheFileInsteadOfThrowingSomethingElse() {
		// Gson 2.10, which the game loads, throws NumberFormatException here; 2.13 throws MalformedJsonException.
		assertThatThrownBy(() -> parse("{\"a.b.name\": \"\\u12zz\"}")).isInstanceOf(IOException.class);
	}

	@Test
	void skipsInvisibleAndDirectionControlCharacters() throws IOException {
		// JSON escapes: a right-to-left override, a zero-width space, a line separator and a lone surrogate.
		LangFile file = parse("{\"a.b.name\": \"x\\u202Ey\", \"a.c.name\": \"x\\u200By\", \"a.d.name\": \"x\\u2028y\","
			+ " \"a.e.name\": \"x\\uD800y\", \"a.f.name\": \"Ítems «ok»\"}");

		assertThat(file.entries()).containsOnlyKeys("a.f.name");
		assertThat(file.skipped()).isEqualTo(4);
	}

	@Test
	void rejectsAFileOverTheSizeLimit() {
		byte[] big = new byte[LangFile.MAX_BYTES + 1];
		assertThatThrownBy(() -> LangFile.parse(big)).isInstanceOf(IOException.class);
	}
}
