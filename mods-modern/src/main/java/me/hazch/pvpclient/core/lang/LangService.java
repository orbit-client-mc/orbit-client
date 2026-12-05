package me.hazch.pvpclient.core.lang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Finds the text of a key in the game's language. For each code of the {@link LangCodes#chain chain}, most specific
 * first, each source is asked: its downloaded file (or the one saved from the last download) before the one in the
 * jar. A language is loaded, and asked for once per run, the first time it is needed. Safe from any thread.
 *
 * <p>{@link #revision()} changes whenever a lookup could give another text (the game language changed, or a file
 * loaded or arrived), so callers can keep a resolved text until then.
 */
public final class LangService {

	/** The texts of one source for one code: downloaded over bundled. */
	private record Layers(Map<String, String> downloaded, Map<String, String> bundled) {

		static final Layers EMPTY = new Layers(Map.of(), Map.of());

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
	private final List<LangSource> sources;
	/** Per code, one layer per source, in the order of {@link #sources}. */
	private final AtomicReference<Map<String, List<Layers>>> byCode = new AtomicReference<>(Map.of());
	private final Set<String> requested = ConcurrentHashMap.newKeySet();
	/** Starts above the 0 that {@link ClientLang} gives before a service is installed, so texts read then refresh. */
	private final AtomicInteger revision = new AtomicInteger(1);
	private volatile Resolved resolved = new Resolved(null, List.of(LangCodes.FALLBACK));

	/** @param language the game's language code, such as {@code es_ES}; may give null before options load */
	public LangService(Supplier<String> language, List<LangSource> sources) {
		this.language = Objects.requireNonNull(language, "language");
		this.sources = List.copyOf(sources);
	}

	public LangService(Supplier<String> language, LangSource source) {
		this(language, List.of(source));
	}

	/** The text of {@code key}, or {@code fallback} when no file of the language chain has it. */
	public String text(String key, String fallback) {
		for (String code : chain()) {
			List<Layers> layers = byCode.get().get(code);
			if (layers == null) {
				layers = load(code);
			}
			for (Layers layer : layers) {
				String text = layer.find(key);
				if (text != null) {
					return text;
				}
			}
		}
		return fallback;
	}

	/** Changes whenever {@link #text} could give another result than before. */
	public int revision() {
		chain();
		return revision.get();
	}

	private List<String> chain() {
		String now = language.get();
		Resolved last = resolved;
		if (!Objects.equals(now, last.language())) {
			last = new Resolved(now, LangCodes.chain(now));
			resolved = last;
			revision.incrementAndGet();
		}
		return last.chain();
	}

	private List<Layers> load(String code) {
		if (!requested.add(code)) {
			// Another thread is loading it; until then only the declared text shows.
			return byCode.get().getOrDefault(code, List.of());
		}
		List<Layers> loaded = new ArrayList<>(sources.size());
		for (LangSource source : sources) {
			loaded.add(new Layers(safely(() -> source.saved(code)), safely(() -> source.bundled(code))));
		}
		putAll(code, loaded);
		for (int index = 0; index < sources.size(); index++) {
			refresh(code, index);
		}
		return List.copyOf(loaded);
	}

	private void refresh(String code, int index) {
		try {
			sources.get(index).refresh(code, fresh -> replace(code, index, Map.copyOf(fresh)));
		} catch (RuntimeException e) {
			LOGGER.warn("Could not ask for the texts of {}", code, e);
		}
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

	private void putAll(String code, List<Layers> layers) {
		update(code, old -> List.copyOf(layers));
	}

	private void replace(String code, int index, Map<String, String> fresh) {
		update(code, old -> {
			List<Layers> next = new ArrayList<>(old == null ? List.of() : old);
			while (next.size() <= index) {
				next.add(Layers.EMPTY);
			}
			next.set(index, new Layers(fresh, next.get(index).bundled()));
			return List.copyOf(next);
		});
	}

	private void update(String code, UnaryOperator<List<Layers>> change) {
		byCode.updateAndGet(old -> {
			Map<String, List<Layers>> next = new HashMap<>(old);
			next.put(code, change.apply(old.get(code)));
			return Map.copyOf(next);
		});
		revision.incrementAndGet();
	}
}
