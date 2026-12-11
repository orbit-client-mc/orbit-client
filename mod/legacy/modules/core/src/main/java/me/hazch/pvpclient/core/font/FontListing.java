package me.hazch.pvpclient.core.font;

import java.util.List;
import java.util.Locale;

import me.hazch.pvpclient.core.font.FontCatalog.Entry;

/** What the font screen shows of the catalog: the fonts that match, and one page of them. */
public final class FontListing {

	/** The categories offered as filters; others show under "all". */
	public static final List<String> CATEGORIES = List.of("sans-serif", "serif", "monospace", "display", "handwriting");

	private FontListing() {
	}

	/** @param category one of {@link #CATEGORIES}, or null for all */
	public static List<Entry> filter(List<Entry> all, String category, String query) {
		String wanted = query.strip().toLowerCase(Locale.ROOT);
		return all.stream()
			.filter(entry -> category == null || category.equals(entry.category()))
			.filter(entry -> wanted.isEmpty() || entry.family().toLowerCase(Locale.ROOT).contains(wanted))
			.toList();
	}

	/** At least 1, so that an empty list is page 1 of 1. */
	public static int pageCount(int size, int pageSize) {
		return Math.max(1, (size + pageSize - 1) / pageSize);
	}

	public static int clampPage(int page, int size, int pageSize) {
		return Math.max(0, Math.min(page, pageCount(size, pageSize) - 1));
	}

	public static List<Entry> page(List<Entry> list, int page, int pageSize) {
		int from = Math.min(list.size(), clampPage(page, list.size(), pageSize) * pageSize);
		return list.subList(from, Math.min(list.size(), from + pageSize));
	}
}
