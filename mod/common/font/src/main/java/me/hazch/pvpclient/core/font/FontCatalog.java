package me.hazch.pvpclient.core.font;

import java.util.List;

/**
 * The fonts that can be installed for the game's text, as the font screen shows them. The font module implements it
 * and installs it in {@link FontCatalogs}; the screens only see this. Client thread only, except that the list
 * arrives from another thread.
 */
public interface FontCatalog {

	/** The card whose settings sheet offers to browse the catalog. */
	String FEATURE_KEY = "font.customFont";

	enum Load { LOADING, READY, FAILED }

	enum Status { AVAILABLE, DOWNLOADING, INSTALLED, IN_USE, FAILED }

	/** Why a font could not be installed; only {@link #DOWNLOAD} is worth trying again. */
	enum Problem {
		DOWNLOAD, TOO_BIG, UNUSABLE, MISSING;

		public boolean canRetry() {
			return this == DOWNLOAD;
		}
	}

	/**
	 * @param id       a lowercase slug, safe to put in a path and in an address
	 * @param family   the name to show: printable Latin text, short
	 * @param category as the catalog says ({@code sans-serif}, {@code serif}, ...)
	 */
	record Entry(String id, String family, String category) {
	}

	/** The screen opened: gets the list if it has none or an old one. */
	void open();

	Load load();

	/** Sorted by family. The same list until the catalog changes. */
	List<Entry> entries();

	Status status(String id);

	/** Why {@code id} is {@link Status#FAILED}; null for any other status. */
	Problem problem(String id);

	/** Installs {@code id} if it is not, and makes it the game's font. */
	void use(String id);
}
