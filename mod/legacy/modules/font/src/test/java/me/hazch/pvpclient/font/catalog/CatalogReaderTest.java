package me.hazch.pvpclient.font.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import org.junit.jupiter.api.Test;

class CatalogReaderTest {

	private static String font(String id, String family, String category, String subsets, String weights, String styles) {
		return """
			{"id":"%s","family":"%s","category":"%s","subsets":%s,"weights":%s,"styles":%s,"license":"OFL-1.1"}"""
			.formatted(id, family, category, subsets, weights, styles);
	}

	private static String regular(String id, String family, String category) {
		return font(id, family, category, "[\"latin\",\"cyrillic\"]", "[300,400,700]", "[\"normal\",\"italic\"]");
	}

	private static List<Entry> parse(String json) throws IOException {
		return CatalogReader.parse(json.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void readsTheFieldsAndSortsByFamily() throws IOException {
		List<Entry> entries = parse("[" + regular("lora", "Lora", "serif") + "," + regular("inter", "Inter", "sans-serif") + "]");

		assertThat(entries).containsExactly(new Entry("inter", "Inter", "sans-serif"), new Entry("lora", "Lora", "serif"));
	}

	@Test
	void dropsWhatHasNoRegularLatinFile() throws IOException {
		List<Entry> entries = parse("[" + font("a", "A", "serif", "[\"cyrillic\"]", "[400]", "[\"normal\"]") + ","
			+ font("b", "B", "serif", "[\"latin\"]", "[700]", "[\"normal\"]") + ","
			+ font("c", "C", "serif", "[\"latin\"]", "[400]", "[\"italic\"]") + "," + regular("d", "D", "serif") + "]");

		assertThat(entries).extracting(Entry::id).containsExactly("d");
	}

	@Test
	void dropsSymbolFontsAndUnknownCategoriesBecomeOther() throws IOException {
		List<Entry> entries = parse("[" + regular("symbols", "Symbols", "icons") + "," + regular("odd", "Odd", "Weird Kind!") + "]");

		assertThat(entries).containsExactly(new Entry("odd", "Odd", "other"));
	}

	@Test
	void dropsIdsThatAreNotSlugs() throws IOException {
		List<Entry> entries = parse("[" + regular("../x", "X", "serif") + "," + regular("A", "A", "serif") + ","
			+ regular("a b", "Ab", "serif") + "," + regular("a%2f", "Ac", "serif") + "," + regular("ok-1", "Ok", "serif") + "]");

		assertThat(entries).extracting(Entry::id).containsExactly("ok-1");
	}

	@Test
	void dropsFamiliesThatCannotBeShown() throws IOException {
		String longName = "L".repeat(80);
		List<Entry> entries = parse("[" + regular("a", longName, "serif") + "," + regular("b", "Ctrl\\u0007", "serif") + ","
			+ regular("c", "\\u6f22\\u5b57", "serif") + "," + regular("d", "Fine Name", "serif") + "]");

		assertThat(entries).extracting(Entry::id).containsExactly("d");
	}

	@Test
	void skipsEntriesAndFieldsOfTheWrongType() throws IOException {
		List<Entry> entries = parse("[1, \"text\", null, [[1]], {\"id\":5,\"family\":\"X\"}, "
			+ "{\"id\":\"w\",\"family\":\"W\",\"category\":\"serif\",\"subsets\":\"latin\",\"weights\":[\"400\"],\"styles\":[]}, "
			+ "{\"id\":\"ok\",\"family\":\"Ok\",\"category\":\"serif\",\"subsets\":[\"latin\",{\"a\":[1]}],\"weights\":[400,null],"
			+ "\"styles\":[\"normal\"],\"extra\":{\"deep\":[[[[1]]]]}}]");

		assertThat(entries).extracting(Entry::id).containsExactly("ok");
	}

	/** Newer Gson refuses past 255 levels, older ones skip it without recursing; neither may overflow the stack. */
	@Test
	void deepNestingIsRefusedOrSkippedButNeverOverflows() {
		String deep = "[".repeat(200_000) + "]".repeat(200_000);

		assertThatCode(() -> parseOrRefuse("[" + deep + "," + regular("ok", "Ok", "serif") + "]"))
			.doesNotThrowAnyException();
		assertThatCode(() -> parseOrRefuse("[{\"id\":\"x\",\"extra\":" + deep + "}]")).doesNotThrowAnyException();
	}

	private static void parseOrRefuse(String json) {
		try {
			parse(json);
		} catch (IOException refused) {
			// Allowed: the list is refused whole.
		}
	}

	@Test
	void keepsNoMoreThanTheLimit() throws IOException {
		StringBuilder json = new StringBuilder("[");
		for (int i = 0; i < 5200; i++) {
			json.append(i == 0 ? "" : ",").append(regular("f" + i, "F" + i, "serif"));
		}

		assertThat(parse(json.append("]").toString())).hasSize(5000);
	}

	@Test
	void refusesWhatIsNotAJsonArray() {
		assertThatThrownBy(() -> parse("{\"id\":\"a\"}")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("[{\"id\":")).isInstanceOf(IOException.class);
		assertThatThrownBy(() -> parse("")).isInstanceOf(IOException.class);
	}
}
