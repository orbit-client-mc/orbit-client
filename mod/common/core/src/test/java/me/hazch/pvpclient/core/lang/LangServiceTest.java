package me.hazch.pvpclient.core.lang;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

class LangServiceTest {

	/** Files given per code; downloads wait until {@link #arrive} is called. */
	private static class FakeSource implements LangSource {

		final Map<String, Map<String, String>> bundled = new HashMap<>();
		final Map<String, Map<String, String>> saved = new HashMap<>();
		final Map<String, Consumer<Map<String, String>>> pending = new HashMap<>();
		final List<String> asked = new ArrayList<>();

		@Override
		public Map<String, String> bundled(String code) {
			return bundled.getOrDefault(code, Map.of());
		}

		@Override
		public Map<String, String> saved(String code) {
			return saved.getOrDefault(code, Map.of());
		}

		@Override
		public void refresh(String code, Consumer<Map<String, String>> onFresh) {
			asked.add(code);
			pending.put(code, onFresh);
		}

		void arrive(String code, Map<String, String> texts) {
			pending.get(code).accept(texts);
		}
	}

	private final FakeSource source = new FakeSource();
	private final AtomicReference<String> language = new AtomicReference<>("es_AR");
	private final LangService service = new LangService(language::get, source);

	@Test
	void withoutATranslationTheDeclaredTextIsShown() {
		assertThat(service.text("feature.pvp.rawInput.name", "Declared")).isEqualTo("Declared");
	}

	@Test
	void theMostSpecificLanguageWinsThenItsLanguageThenEnglish() {
		source.bundled.put("en", Map.of("a.b.name", "English", "a.c.name", "Only English"));
		source.bundled.put("es", Map.of("a.b.name", "Español"));

		assertThat(service.text("a.b.name", "x")).isEqualTo("Español");
		assertThat(service.text("a.c.name", "x")).isEqualTo("Only English");
	}

	@Test
	void aSavedOrDownloadedTextReplacesTheBundledOne() {
		source.bundled.put("es", Map.of("a.b.name", "Del jar", "a.c.name", "Del jar"));
		source.saved.put("es", Map.of("a.b.name", "Guardado"));

		assertThat(service.text("a.b.name", "x")).isEqualTo("Guardado");

		source.arrive("es", Map.of("a.c.name", "Descargado"));
		assertThat(service.text("a.c.name", "x")).isEqualTo("Descargado");
		// The download replaces the saved file as a whole; the bundled text is still underneath.
		assertThat(service.text("a.b.name", "x")).isEqualTo("Del jar");
	}

	@Test
	void eachLanguageIsAskedForOnce() {
		service.text("a.b.name", "x");
		service.text("a.b.name", "x");

		assertThat(source.asked).containsExactly("es_ar", "es", "en");
	}

	@Test
	void aSourceThatThrowsNeverReachesTheCallerAndIsStillRefreshed() {
		LangSource broken = new FakeSource() {
			@Override
			public Map<String, String> saved(String code) {
				throw new NumberFormatException("bad escape");
			}
		};
		LangService withBroken = new LangService(() -> "es", broken);

		assertThat(withBroken.text("a.b.name", "Declared")).isEqualTo("Declared");
		assertThat(((FakeSource) broken).asked).contains("es");
	}

	@Test
	void changingTheGameLanguageSwitchesTheTexts() {
		source.bundled.put("es", Map.of("a.b.name", "Español"));
		source.bundled.put("en", Map.of("a.b.name", "English"));
		assertThat(service.text("a.b.name", "x")).isEqualTo("Español");

		language.set("en_US");

		assertThat(service.text("a.b.name", "x")).isEqualTo("English");
		assertThat(source.asked).contains("en_us");
	}
}
