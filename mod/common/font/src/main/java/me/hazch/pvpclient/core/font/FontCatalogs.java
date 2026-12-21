package me.hazch.pvpclient.core.font;

import java.util.Objects;
import java.util.Optional;

/** Where the font module puts its {@link FontCatalog} for the screens to find. */
public final class FontCatalogs {

	private static volatile FontCatalog installed;

	private FontCatalogs() {
	}

	public static void install(FontCatalog catalog) {
		installed = Objects.requireNonNull(catalog, "catalog");
	}

	/** Empty when the font module is not loaded. */
	public static Optional<FontCatalog> get() {
		return Optional.ofNullable(installed);
	}
}
