package me.hazch.pvpclient.core.lang;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Finds the text of a key in the game's language. For each code of the {@link LangCodes#chain chain}, most specific
 * first, the downloaded file (or the one saved from the last download) is looked in before the one in the jar. A
 * language is loaded, and asked for once per run, the first time it is needed. Safe from any thread.
 */
public final class LangService {

	/** The texts of one code: downloaded over bundled. */
	private record Layers(Map<String, String> downloaded, Map<String, String> bundled) {

		String find(String key) {
			String text = downloaded.get(key);
			return text != null ? text : bundled.get(key);
		}
	}

	/** The game language last asked about and its chain, so the chain is not rebuilt on every lookup. */
	private record Resolved(String language, List<String> chain) {
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Lang");

	private final Supplier<String> language;
	private final LangSource source;
	private final AtomicReference<Map<String, Layers>> byCode = new AtomicReference<>(Map.of());
	private final Set<String> requested = ConcurrentHashMap.newKeySet();
	private volatile Resolved resolved = new Resolved(null, List.of(LangCodes.FALLBACK));

	/** @param language the game's language code, such as {@code es_ES}; may give null before options load */
	public LangService(Supplier<String> language, LangSource source) {
		this.language = Objects.requireNonNull(language, "language");
		this.source = Objects.requireNonNull(source, "source");
	}

	/** The text of {@code key}, or {@code fallback} when no file of the language chain has it. */
	public String text(String key, String fallback) {
		Map<String, Layers> current = byCode.get();
		for (String code : chain()) {
			Layers layers = current.get(code);
			if (layers == null) {
				layers = load(code);
			}
			String text = layers.find(key);
			if (text != null) {
				return text;
			}
		}
		return fallback;
	}

	private List<String> chain() {
		String now = language.get();
		Resolved last = resolved;
		if (!Objects.equals(now, last.language())) {
			last = new Resolved(now, LangCodes.chain(now));
			resolved = last;
		}
		return last.chain();
	}

	private Layers load(String code) {
		if (!requested.add(code)) {
			// Another thread is loading it; until then only the declared text shows.
			return byCode.get().getOrDefault(code, new Layers(Map.of(), Map.of()));
		}
		Layers layers = new Layers(safely(() -> source.saved(code)), safely(() -> source.bundled(code)));
		put(code, layers);
		try {
			source.refresh(code, fresh -> put(code, new Layers(Map.copyOf(fresh), layers.bundled())));
		} catch (RuntimeException e) {
			LOGGER.warn("Could not ask for the texts of {}", code, e);
		}
		return layers;
	}

	/**
	 * A source should not throw, but this runs on the render thread from a screen's paint, where an exception closes
	 * the game; and a saved file that broke the load must still be replaced by the refresh after it.
	 */
	private static Map<String, String> safely(Supplier<Map<String, String>> read) {
		try {
			return read.get();
		} catch (RuntimeException e) {
			LOGGER.warn("Could not read a language file", e);
			return Map.of();
		}
	}

	private void put(String code, Layers layers) {
		byCode.updateAndGet(old -> {
			Map<String, Layers> next = new HashMap<>(old);
			next.put(code, layers);
			return Map.copyOf(next);
		});
	}
}
