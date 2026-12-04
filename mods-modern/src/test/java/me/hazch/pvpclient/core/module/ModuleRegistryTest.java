package me.hazch.pvpclient.core.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	void timesEveryModuleItInitializesEvenOneThatFails() {
		List<String> timed = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(new FakeModule("b", new ArrayList<>(), null),
			new FakeModule("a", new ArrayList<>(), new IllegalStateException("boom"))));

		registry.initializeAllTimed((id, nanos) -> {
			assertThat(nanos).isNotNegative();
			timed.add(id);
		});

		assertThat(timed).containsExactly("a", "b");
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

	private record DeclaringModule(String id, List<Feature> declared) implements ClientModule {
		@Override
		public void initialize() {
		}

		@Override
		public List<Feature> features() {
			return declared;
		}
	}

	private static Feature key(String id) {
		return Feature.key(id, "Name " + id, "Description", FeatureCategory.HUD, () -> "F8");
	}

	@Test
	void collectsFeaturesOfStartedModulesInModuleOrder() {
		ModuleRegistry registry = new ModuleRegistry(List.of(
			new DeclaringModule("pvp", List.of(key("b"))),
			new DeclaringModule("hud", List.of(key("a"), key("c"))),
			new DeclaringModule("broken", List.of(key("x")))));

		List<ModuleFeature> features = registry.featuresOf(List.of("hud", "pvp"), failure -> {
		});

		assertThat(features).extracting(ModuleFeature::key).containsExactly("hud.a", "hud.c", "pvp.b");
	}

	@Test
	void leavesOutAModuleThatRepeatsAnId() {
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(
			new DeclaringModule("hud", List.of(key("a"), key("a"))),
			new DeclaringModule("pvp", List.of(key("a")))));

		List<ModuleFeature> features = registry.featuresOf(List.of("hud", "pvp"), failures::add);

		assertThat(features).extracting(ModuleFeature::key).containsExactly("pvp.a");
		assertThat(failures).singleElement().satisfies(f -> assertThat(f.module().id()).isEqualTo("hud"));
	}

	@Test
	void leavesOutAModuleWhoseFeaturesThrow() {
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ClientModule throwing = new ClientModule() {
			@Override
			public String id() {
				return "bad";
			}

			@Override
			public void initialize() {
			}

			@Override
			public List<Feature> features() {
				throw new IllegalStateException("boom");
			}
		};
		ModuleRegistry registry = new ModuleRegistry(List.of(throwing, new DeclaringModule("hud", List.of(key("a")))));

		List<ModuleFeature> features = registry.featuresOf(List.of("bad", "hud"), failures::add);

		assertThat(features).extracting(ModuleFeature::key).containsExactly("hud.a");
		assertThat(failures).singleElement().satisfies(f -> assertThat(f.cause()).hasMessage("boom"));
	}

	private record OptionModule(String id, List<Option<?>> options, List<Feature> declared, List<HudElement> elements)
			implements ClientModule {
		@Override
		public void initialize() {
		}

		@Override
		public List<Feature> features() {
			return declared;
		}

		@Override
		public List<HudElement> hudElements() {
			return elements;
		}
	}

	@Test
	void leavesOutAToggleWhoseOptionIsNotDeclared() {
		Option.Bool undeclared = Option.bool("hud", "missing", true);
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(new OptionModule("hud", List.of(),
			List.of(Feature.toggle("a", "A", "Description", FeatureCategory.HUD, undeclared)), List.of())));

		assertThat(registry.featuresOf(List.of("hud"), failures::add)).isEmpty();
		assertThat(failures).singleElement().satisfies(f -> assertThat(f.cause()).hasMessageContaining("hud.missing"));
	}

	@Test
	void acceptsSettingsWhoseOptionsAreDeclared() {
		Option.Bool enabled = Option.bool("hud", "enabled", true);
		Option.IntRange size = Option.intRange("hud", "size", 1, 10, 5);
		Feature feature = Feature.toggle("a", "A", "Description", FeatureCategory.HUD, enabled)
			.withSettings(Setting.of(size, "Tamaño", "px"));
		ModuleRegistry registry = new ModuleRegistry(List.of(new OptionModule("hud", List.of(enabled, size),
			List.of(feature), List.of())));

		assertThat(registry.featuresOf(List.of("hud"), failure -> {
		})).extracting(ModuleFeature::key).containsExactly("hud.a");
	}

	@Test
	void collectsHudElementsOfStartedModulesAndDropsInvalidOnes() {
		Option.Bool undeclared = Option.bool("net", "missing", true);
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(
			new OptionModule("hud", List.of(), List.of(), List.of(new StubElement("fps", List.of()), new StubElement("cps", List.of()))),
			new OptionModule("net", List.of(), List.of(), List.of(new StubElement("ping", List.of(Setting.of(undeclared, "Ping"))))),
			new OptionModule("dup", List.of(), List.of(), List.of(new StubElement("a", List.of()), new StubElement("a", List.of()))),
			new OptionModule("off", List.of(), List.of(), List.of(new StubElement("x", List.of())))));

		List<ModuleHudElement> elements = registry.hudElementsOf(List.of("hud", "net", "dup"), failures::add);

		assertThat(elements).extracting(ModuleHudElement::key).containsExactly("hud.fps", "hud.cps");
		assertThat(failures).extracting(f -> f.module().id()).containsExactlyInAnyOrder("net", "dup");
	}

	@Test
	void dropsAHudElementWhoseSharedLookUsesUndeclaredOptions() {
		Option.Bool undeclared = Option.bool("net", "missing", true);
		List<ModuleRegistry.Failure> failures = new ArrayList<>();
		ModuleRegistry registry = new ModuleRegistry(List.of(new OptionModule("net", List.of(), List.of(),
			List.of(new StubElement("ping", List.of(), List.of(Setting.of(undeclared, "Fondo")))))));

		assertThat(registry.hudElementsOf(List.of("net"), failures::add)).isEmpty();
		assertThat(failures).singleElement().satisfies(f -> assertThat(f.cause()).hasMessageContaining("net.missing"));
	}

	private record StubElement(String id, List<Setting> settings, List<Setting> generalSettings) implements HudElement {

		StubElement(String id, List<Setting> settings) {
			this(id, settings, List.of());
		}

		@Override
		public String name() {
			return id;
		}

		@Override
		public String description() {
			return id;
		}

		@Override
		public HudPlacement defaultPlacement() {
			return HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0);
		}

		@Override
		public void update(Minecraft minecraft, boolean preview) {
		}

		@Override
		public int width() {
			return 10;
		}

		@Override
		public int height() {
			return 10;
		}

		@Override
		public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		}
	}
}
