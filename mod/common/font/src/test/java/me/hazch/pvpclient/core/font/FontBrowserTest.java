package me.hazch.pvpclient.core.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import org.junit.jupiter.api.Test;

class FontBrowserTest {

	private static class Stub implements FontCatalog {
		List<Entry> entries = List.of();
		int calls;

		@Override public void open() { }
		@Override public Load load() { return Load.READY; }
		@Override public List<Entry> entries() { calls++; return entries; }
		@Override public Status status(String id) { return Status.AVAILABLE; }
		@Override public Problem problem(String id) { return null; }
		@Override public void use(String id) { }
	}

	private final Stub catalog = new Stub();
	private final FontBrowser browser = new FontBrowser(catalog);

	private void fonts(int count) {
		catalog.entries = IntStream.range(0, count)
			.mapToObj(i -> new Entry("f" + i, "Font " + i, i % 2 == 0 ? "serif" : "sans-serif")).toList();
	}

	@Test
	void showsPagesOfTheListAndTurnsWithinItsEnds() {
		fonts(20);
		browser.setPageSize(8);

		assertThat(browser.pageCount()).isEqualTo(3);
		assertThat(browser.pageEntries()).hasSize(8);
		browser.turnPage(-1);
		assertThat(browser.page()).isZero();
		browser.turnPage(5);
		assertThat(browser.page()).isEqualTo(2);
		assertThat(browser.pageEntries()).hasSize(4);
	}

	@Test
	void filteringGoesBackToTheFirstPage() {
		fonts(40);
		browser.setPageSize(5);
		browser.turnPage(3);

		browser.selectCategory("serif");
		assertThat(browser.page()).isZero();
		assertThat(browser.shown()).hasSize(20);

		browser.turnPage(2);
		browser.type('1');
		assertThat(browser.page()).isZero();
		assertThat(browser.shown()).allMatch(entry -> entry.family().contains("1"));
	}

	@Test
	void keepsThePageInsideTheListWhenTheRowsThatFitChange() {
		fonts(20);
		browser.setPageSize(2);
		browser.turnPage(9);
		assertThat(browser.page()).isEqualTo(9);

		browser.setPageSize(8);

		assertThat(browser.page()).isEqualTo(2);
	}

	@Test
	void filtersOnlyWhenSomethingChanged() {
		fonts(20);
		List<Entry> first = browser.shown();

		assertThat(browser.shown()).isSameAs(first);

		fonts(21);
		assertThat(browser.shown()).isNotSameAs(first).hasSize(21);
	}

	@Test
	void keepsThePageWhenTheListGrowsUnderIt() {
		fonts(3);
		browser.setPageSize(2);
		browser.turnPage(1);

		fonts(30);

		assertThat(browser.page()).isEqualTo(1);
		assertThat(browser.shown()).hasSize(30);
	}

	@Test
	void limitsAndErasesTheSearchText() {
		fonts(1);
		for (int i = 0; i < 50; i++) {
			browser.type('a');
		}

		assertThat(browser.query()).hasSize(FontBrowser.MAX_QUERY);
		browser.eraseLast();
		assertThat(browser.query()).hasSize(FontBrowser.MAX_QUERY - 1);
	}

	@Test
	void anEmptyListIsOnePage() {
		assertThat(browser.pageCount()).isEqualTo(1);
		assertThat(browser.pageEntries()).isEmpty();
	}
}
