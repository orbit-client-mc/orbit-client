package me.hazch.pvpclient.core.font;

import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.font.FontCatalog.Entry;

/**
 * What is being looked at in the font screen: the filter, the search text and the page. The list that matches is made
 * again only when the catalog's list, the filter or the text changes, never per frame. Client thread only.
 */
public final class FontBrowser {

	public static final int MAX_QUERY = 32;

	private final FontCatalog catalog;
	private String category;
	private String query = "";
	private int page;
	private int pageSize = 1;

	private List<Entry> source = List.of();
	private String shownCategory;
	private String shownQuery = "";
	private List<Entry> shown = List.of();

	public FontBrowser(FontCatalog catalog) {
		this.catalog = Objects.requireNonNull(catalog, "catalog");
	}

	public FontCatalog catalog() {
		return catalog;
	}

	/** One of {@link FontListing#CATEGORIES}, or null for all. */
	public String category() {
		return category;
	}

	public String query() {
		return query;
	}

	public void selectCategory(String selected) {
		category = selected;
		page = 0;
	}

	public void type(char character) {
		if (query.length() < MAX_QUERY) {
			setQuery(query + character);
		}
	}

	public void eraseLast() {
		if (!query.isEmpty()) {
			setQuery(query.substring(0, query.length() - 1));
		}
	}

	private void setQuery(String text) {
		query = text;
		page = 0;
	}

	/** The fonts that match; the same list while nothing it depends on changes. */
	public List<Entry> shown() {
		List<Entry> all = catalog.entries();
		if (all != source || !Objects.equals(category, shownCategory) || !query.equals(shownQuery)) {
			source = all;
			shownCategory = category;
			shownQuery = query;
			shown = FontListing.filter(all, category, query);
			page = FontListing.clampPage(page, shown.size(), pageSize);
		}
		return shown;
	}

	/** How many rows fit; the page stays within the list. */
	public void setPageSize(int size) {
		pageSize = Math.max(1, size);
		page = FontListing.clampPage(page, shown().size(), pageSize);
	}

	public int page() {
		return page;
	}

	public int pageCount() {
		return FontListing.pageCount(shown().size(), pageSize);
	}

	public List<Entry> pageEntries() {
		return FontListing.page(shown(), page, pageSize);
	}

	public void turnPage(int by) {
		page = FontListing.clampPage(page + by, shown().size(), pageSize);
	}
}
