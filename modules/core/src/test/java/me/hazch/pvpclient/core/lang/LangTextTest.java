package me.hazch.pvpclient.core.lang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LangTextTest {

	@AfterEach
	void forgetTheLanguage() {
		ClientLang.reset();
	}

	@Test
	void markersAreFilledInOrderAndLeftWhenThereIsNoValue() {
		assertThat(LangText.fill("{0} FPS", 144)).isEqualTo("144 FPS");
		assertThat(LangText.fill("{1} de {0}", "a", "b")).isEqualTo("b de a");
		assertThat(LangText.fill("{0} y {2}", "a")).isEqualTo("a y {2}");
		assertThat(LangText.fill("100 % {x}", 1)).isEqualTo("100 % {x}");
		assertThat(LangText.fill("sin marcas")).isEqualTo("sin marcas");
	}

	@Test
	void keysMustFollowTheFileGrammarAndHaveAFallback() {
		assertThatThrownBy(() -> LangText.of("nodots", "x")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> LangText.of("a.b_c", "x")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> LangText.of("a.b", "")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void followsTheLanguageAndArrivingFiles() {
		Map<String, Map<String, String>> bundled = new HashMap<>();
		bundled.put("es", Map.of("text.gui.search", "Buscar…"));
		bundled.put("en", Map.of("text.gui.search", "Search…"));
		AtomicReference<Consumer<Map<String, String>>> pendingEnglish = new AtomicReference<>();
		LangSource source = new LangSource() {
			@Override
			public Map<String, String> bundled(String code) {
				return bundled.getOrDefault(code, Map.of());
			}

			@Override
			public Map<String, String> saved(String code) {
				return Map.of();
			}

			@Override
			public void refresh(String code, Consumer<Map<String, String>> onFresh) {
				if (code.equals("en")) {
					pendingEnglish.set(onFresh);
				}
			}
		};
		AtomicReference<String> language = new AtomicReference<>("es_ES");
		ClientLang.install(new LangService(language::get, source));
		LangText search = LangText.of("text.gui.search", "Buscar");

		assertThat(search.get()).isEqualTo("Buscar…");
		language.set("en_US");
		assertThat(search.get()).isEqualTo("Search…");
		pendingEnglish.get().accept(Map.of("text.gui.search", "Find…"));
		assertThat(search.get()).isEqualTo("Find…");
	}
}
