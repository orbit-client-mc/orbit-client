package me.hazch.pvpclient.core.lang;

import java.util.Map;
import java.util.function.Consumer;

/** Where the texts of one language come from. Each method gets a valid {@link LangCodes code}; none throws. */
public interface LangSource {

	/** The file inside the client jar; empty when there is none. */
	Map<String, String> bundled(String code);

	/** The last downloaded file; empty when there is none. */
	Map<String, String> saved(String code);

	/**
	 * Asks for the current file in the background and hands it to {@code onFresh} when it arrives (empty when the
	 * language has no file any more). Nothing is handed over if the request fails.
	 */
	void refresh(String code, Consumer<Map<String, String>> onFresh);
}
