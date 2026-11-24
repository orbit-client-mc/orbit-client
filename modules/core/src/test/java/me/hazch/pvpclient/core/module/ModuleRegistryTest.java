package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ModuleRegistryTest {

	private record FakeModule(String id, List<String> calls, RuntimeException failure) implements ClientModule {
		@Override
		public void initialize() {
			calls.add(id);
			if (failure != null) {
				throw failure;
			}
		}
	}

	@Test
	void initializesModulesInIdOrder() {
		List<String> calls = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(new FakeModule("ui", calls, null), new FakeModule("security", calls, null)));

		List<String> started = registry.initializeAll(failure -> {
		});

		assertThat(calls).containsExactly("security", "ui");
		assertThat(started).containsExactly("security", "ui");
	}

	@Test
	void failingModuleIsReportedAndDoesNotStopTheOthers() {
		List<String> calls = new ArrayList<>();
		IllegalStateException boom = new IllegalStateException("boom");
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(new FakeModule("a", calls, boom), new FakeModule("b", calls, null)));

		List<String> started = registry.initializeAll(failures::add);

		assertThat(calls).containsExactly("a", "b");
		assertThat(started).containsExactly("b");
		assertThat(failures).singleElement().satisfies(f -> {
			assertThat(f.module().id()).isEqualTo("a");
			assertThat(f.cause()).isSameAs(boom);
		});
	}

	@Test
	void exposesAnImmutableModuleList() {
		ModuleRegistry registry = new ModuleRegistry(new ArrayList<>(List.of(new FakeModule("a", new ArrayList<>(), null))));

		assertThat(registry.modules()).isUnmodifiable();
	}

	@Test
	void rejectsNullModuleList() {
		assertThatNullPointerException().isThrownBy(() -> new ModuleRegistry(null));
	}
}
