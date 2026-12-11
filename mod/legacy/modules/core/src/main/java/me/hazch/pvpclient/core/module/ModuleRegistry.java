package me.hazch.pvpclient.core.module;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ObjLongConsumer;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Initialises every {@link ClientModule} in a deterministic order. A failing module is logged and
 * skipped so it cannot take the rest of the client down with it.
 */
public final class ModuleRegistry {

	public static final String ENTRYPOINT = "pvpclient:module";

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Modules");

	private final List<ClientModule> modules;

	public ModuleRegistry(List<ClientModule> modules) {
		this.modules = Objects.requireNonNull(modules, "modules").stream()
			.sorted(Comparator.comparing(ClientModule::id))
			.toList();
	}

	/** Initialises all modules and returns the ids that started successfully. */
	public List<String> initializeAll() {
		return initializeAllTimed((id, nanos) -> { });
	}

	/** The same, telling {@code timed} how many nanoseconds each module took. */
	public List<String> initializeAllTimed(ObjLongConsumer<String> timed) {
		return initializeAll(failure -> LOGGER.error("Module '{}' failed to initialise", failure.module().id(), failure.cause()),
			timed);
	}

	List<String> initializeAll(Consumer<Failure> onFailure) {
		return initializeAll(onFailure, (id, nanos) -> { });
	}

	private List<String> initializeAll(Consumer<Failure> onFailure, ObjLongConsumer<String> timed) {
		return modules.stream()
			.filter(module -> {
				long began = System.nanoTime();
				boolean started = tryInitialize(module, onFailure);
				timed.accept(module.id(), System.nanoTime() - began);
				return started;
			})
			.map(ClientModule::id)
			.toList();
	}

	public List<ClientModule> modules() {
		return modules;
	}

	/**
	 * The features of the given (started) modules, in module order. A module whose {@code features()} throws
	 * or repeats an id is logged and left out, like a module that fails to initialise.
	 */
	public List<ModuleFeature> featuresOf(Collection<String> startedIds) {
		return featuresOf(startedIds, failure -> LOGGER.error("Module '{}' declared invalid features", failure.module().id(), failure.cause()));
	}

	List<ModuleFeature> featuresOf(Collection<String> startedIds, Consumer<Failure> onFailure) {
		Set<String> started = Set.copyOf(startedIds);
		List<ModuleFeature> all = new ArrayList<>();
		for (ClientModule module : modules) {
			if (started.contains(module.id())) {
				all.addAll(tryFeatures(module, onFailure));
			}
		}
		return List.copyOf(all);
	}

	private static List<ModuleFeature> tryFeatures(ClientModule module, Consumer<Failure> onFailure) {
		try {
			List<Feature> declared = List.copyOf(module.features());
			Set<String> ids = new HashSet<>();
			Set<Option<?>> options = Set.copyOf(module.options());
			for (Feature feature : declared) {
				if (!ids.add(feature.id())) {
					throw new IllegalStateException("Duplicate feature id '" + feature.id() + "'");
				}
				if (feature instanceof Feature.Toggle toggle) {
					requireDeclared(options, toggle.option(), feature.id());
				}
				requireDeclared(options, feature.settings(), feature.id());
			}
			return declared.stream().map(feature -> new ModuleFeature(module.id(), feature)).toList();
		} catch (RuntimeException | LinkageError e) {
			onFailure.accept(new Failure(module, e));
			return List.of();
		}
	}

	/**
	 * The HUD elements of the given (started) modules, in module order; a module whose {@code hudElements()}
	 * throws, repeats an id or uses undeclared options is logged and left out.
	 */
	public List<ModuleHudElement> hudElementsOf(Collection<String> startedIds) {
		return hudElementsOf(startedIds, failure -> LOGGER.error("Module '{}' declared invalid HUD elements", failure.module().id(), failure.cause()));
	}

	List<ModuleHudElement> hudElementsOf(Collection<String> startedIds, Consumer<Failure> onFailure) {
		Set<String> started = Set.copyOf(startedIds);
		List<ModuleHudElement> all = new ArrayList<>();
		for (ClientModule module : modules) {
			if (started.contains(module.id())) {
				all.addAll(tryHudElements(module, onFailure));
			}
		}
		return List.copyOf(all);
	}

	private static List<ModuleHudElement> tryHudElements(ClientModule module, Consumer<Failure> onFailure) {
		try {
			List<HudElement> declared = List.copyOf(module.hudElements());
			Set<String> ids = new HashSet<>();
			Set<Option<?>> options = Set.copyOf(module.options());
			for (HudElement element : declared) {
				if (element.id() == null || !element.id().matches("[A-Za-z0-9]{1,40}") || !ids.add(element.id())) {
					throw new IllegalStateException("Invalid or duplicate HUD element id '" + element.id() + "'");
				}
				Objects.requireNonNull(element.defaultPlacement(), "defaultPlacement of " + element.id());
				requireDeclared(options, element.generalSettings(), element.id());
				requireDeclared(options, element.settings(), element.id());
				for (Option<?> option : element.frame().options()) {
					requireDeclared(options, option, element.id());
				}
			}
			return declared.stream().map(element -> new ModuleHudElement(module.id(), element)).toList();
		} catch (RuntimeException | LinkageError e) {
			onFailure.accept(new Failure(module, e));
			return List.of();
		}
	}

	private static void requireDeclared(Set<Option<?>> options, List<Setting> settings, String owner) {
		for (Setting setting : settings) {
			requireDeclared(options, setting.option(), owner);
		}
	}

	private static void requireDeclared(Set<Option<?>> options, Option<?> option, String owner) {
		if (!options.contains(option)) {
			throw new IllegalStateException("'" + owner + "' uses option " + option.path() + " that options() does not declare");
		}
	}

	private static boolean tryInitialize(ClientModule module, Consumer<Failure> onFailure) {
		try {
			module.initialize();
			return true;
		} catch (RuntimeException | LinkageError e) {
			onFailure.accept(new Failure(module, e));
			return false;
		}
	}

	record Failure(ClientModule module, Throwable cause) {
	}
}
