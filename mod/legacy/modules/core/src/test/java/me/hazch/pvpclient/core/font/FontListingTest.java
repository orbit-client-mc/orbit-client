package me.hazch.pvpclient.core.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import org.junit.jupiter.api.Test;

class FontListingTest {

	private static final Entry INTER = new Entry("inter", "Inter", "sans-serif");
	private static final Entry LORA = new Entry("lora", "Lora", "serif");
	private static final Entry MONO = new Entry("fira-mono", "Fira Mono", "monospace");
	private static final List<Entry> ALL = List.of(INTER, LORA, MONO);

	@Test
	void keepsEverythingWithoutFilters() {
		assertThat(FontListing.filter(ALL, null, "")).isEqualTo(ALL);
	}

	@Test
	void filtersByCategory() {
		assertThat(FontListing.filter(ALL, "serif", "")).containsExactly(LORA);
	}

	@Test
	void searchesTheFamilyIgnoringCaseAndSurroundingSpaces() {
		assertThat(FontListing.filter(ALL, null, "  MONO ")).containsExactly(MONO);
		assertThat(FontListing.filter(ALL, null, "nothing")).isEmpty();
	}

	@Test
	void combinesCategoryAndSearch() {
		assertThat(FontListing.filter(ALL, "serif", "inter")).isEmpty();
	}

	@Test
	void anEmptyListIsOnePage() {
		assertThat(FontListing.pageCount(0, 8)).isEqualTo(1);
		assertThat(FontListing.page(List.of(), 0, 8)).isEmpty();
	}

	@Test
	void splitsIntoPagesAndClampsThePage() {
		List<Entry> twenty = IntStream.range(0, 20).mapToObj(i -> new Entry("f" + i, "F" + i, "serif")).toList();

		assertThat(FontListing.pageCount(20, 8)).isEqualTo(3);
		assertThat(FontListing.page(twenty, 2, 8)).hasSize(4).first().isEqualTo(twenty.get(16));
		assertThat(FontListing.page(twenty, 99, 8)).isEqualTo(FontListing.page(twenty, 2, 8));
		assertThat(FontListing.page(twenty, -3, 8)).first().isEqualTo(twenty.get(0));
		assertThat(FontListing.clampPage(5, 20, 8)).isEqualTo(2);
	}
}
